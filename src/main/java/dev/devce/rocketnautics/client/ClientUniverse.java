package dev.devce.rocketnautics.client;

import dev.devce.rocketnautics.RocketConfig;
import dev.devce.rocketnautics.RocketNautics;
import dev.devce.rocketnautics.api.orbit.DeepSpaceHelper;
import dev.devce.rocketnautics.client.render.spaceRenderer.PlanetRenderer;
import dev.devce.rocketnautics.content.orbit.universe.DeepSpacePosition;
import dev.devce.rocketnautics.content.orbit.universe.UniverseDefinition;
import it.unimi.dsi.fastutil.Pair;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.ArrayListDeque;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.jetbrains.annotations.Nullable;
import org.orekit.frames.Frame;
import org.orekit.orbits.KeplerianOrbit;
import org.orekit.orbits.Orbit;
import org.orekit.time.AbsoluteDate;
import org.orekit.utils.TimeStampedPVCoordinates;

import java.util.Collections;
import java.util.Iterator;
import java.util.stream.Stream;

/**
 * The client's one copy of the universe the server sent: the universe definition, the universe clock, the player's
 * deep-space position and the orbit prediction drawn from it. Both sky renderers (Modern and Legacy), the hologram
 * table, the helmet HUD, the MFD programs, solar panels and ship lighting read it from here.
 * <p>
 * The Modern renderer used to keep a second copy (UniverseHelper), filled from a copy of every position packet.
 */
@EventBusSubscriber(modid = RocketNautics.MODID, value = Dist.CLIENT)
public final class ClientUniverse {
    private ClientUniverse() {
    }

    private static @Nullable UniverseDefinition UNIVERSE;

    private static long receivedUniverseDateTick = -1;
    private static AbsoluteDate receivedUniverseDate;
    private static float receivedUniverseTickrate;

    private static long receivedPositionTick = -1;
    private static final DeepSpacePosition receivedPosition = new DeepSpacePosition();

    private static final ArrayListDeque<Pair<AbsoluteDate, Orbit>> positionPredictions = new ArrayListDeque<>(100);
    private static final DeepSpacePosition nextPrediction = new DeepSpacePosition();

    private static int getLocalMinecraftTicks() {
        return Minecraft.getInstance().levelRenderer.getTicks();
    }
    public static void receiveUniverse(UniverseDefinition definition) {
        clear();
        UNIVERSE = definition;
    }

    /** Leaving a world: forget its universe and free what the renderers made for its planets. */
    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    private static void clear() {
        UNIVERSE = null;
        receivedPosition.reset();
        nextPrediction.reset();
        positionPredictions.clear();
        receivedPositionTick = -1;
        receivedUniverseDateTick = -1;
        // Per-planet GPU resources are keyed by planet id, which means nothing in another universe.
        DeepSpaceHandler.releaseUniverseResources();
        PlanetRenderer.releaseUniverseResources();
    }

    public static void receiveUniverseTime(long universeTicks, float serverTickRate) {
        receivedUniverseDateTick = getLocalMinecraftTicks();
        receivedUniverseDate = DeepSpaceHelper.getDateByTicks(universeTicks);
        receivedUniverseTickrate = serverTickRate;
    }

    public static @Nullable AbsoluteDate getPredictedUniverseDate(float partial) {
        if (receivedUniverseDateTick == -1) return null;
        return new AbsoluteDate(receivedUniverseDate, (getLocalMinecraftTicks() - receivedUniverseDateTick + partial) * receivedUniverseTickrate / 400f);
    }

    public static boolean hasReceivedPosition() {
        return receivedPositionTick != -1;
    }

    public static void receivePosition(FriendlyByteBuf buf) {
        if (UNIVERSE != null) {
            receivedPositionTick = getLocalMinecraftTicks();
            receivedPosition.read(buf, UNIVERSE);
            positionPredictions.clear();
            receivedPosition.copyTo(nextPrediction);
        }
    }

    public static @Nullable UniverseDefinition getUniverse() {
        return UNIVERSE;
    }

    public static DeepSpacePosition getReceivedPosition() {
        return receivedPosition;
    }

    public static AbsoluteDate getRenderDate(float partial) {
        return getRenderDate(getLocalMinecraftTicks(), partial);
    }

    public static AbsoluteDate getRenderDate(long ticksSince, float partial) {
        return receivedPosition.getLocalUniverseTime().shiftedBy(receivedPosition.getTimescale() * ((double) partial + (ticksSince - receivedPositionTick)) / 20);
    }

    public static Iterator<Vector3D> getPositionPrediction(Frame frame, int upTo) {
        if (UNIVERSE == null) return Collections.emptyIterator();
        AbsoluteDate renderDate = getRenderDate(0);
//        while (positionPredictions.size() > 1 && positionPredictions.get(1).left().isBefore(renderDate)) {
//            positionPredictions.removeFirst();
//        }
        return new Iterator<>() {
            int index = 0;

            @Override
            public boolean hasNext() {
                return index < upTo && index < 10000;
            }

            @Override
            public Vector3D next() {
                while (positionPredictions.size() <= index) {
                    KeplerianOrbit orbit = nextPrediction.getCurrentOrbit();
                    TimeStampedPVCoordinates coords = orbit.getPVCoordinates();
                    if (coords.getDate().isAfterOrEqualTo(renderDate)) {
                        positionPredictions.addLast(Pair.of(coords.getDate(), nextPrediction.getOrbit()));
                    }
                    double correctedAngularVelocity = orbit.getEccentricAnomalyDot() / Mth.lerp(orbit.getE() * orbit.getE(), 1, 1 - coords.getVelocity().normalize().crossProduct(coords.getAcceleration().normalize()).getNorm() / 2);
                    int lookaheadTicks = (int) (20 * Math.toRadians(RocketConfig.CLIENT.orbitPredictionAngularThreshold.get()) / correctedAngularVelocity);
                    nextPrediction.setTimescale(Math.max(1, lookaheadTicks));
                    nextPrediction.propagate(UNIVERSE);
                }
                Pair<AbsoluteDate, Orbit> pair = positionPredictions.get(index);
                index++;
                return pair.right().getPosition(pair.left(), frame);
            }
        };
    }

    public static Stream<AbsoluteDate> getPredictionDates(int maximum) {
        return positionPredictions.stream().map(Pair::left).limit(maximum);
    }

    public static Iterator<Orbit> getPredictionOrbits() {
        return new Iterator<>() {
            int index = 0;
            Orbit previous = null;
            Orbit foundNext = null;

            private void ensureNext() {
                while (foundNext == null && index < positionPredictions.size()) {
                    Orbit find = positionPredictions.get(index).right();
                    if (find != previous) {
                        foundNext = find;
                        previous = find;
                    }
                    index++;
                }
            }

            @Override
            public boolean hasNext() {
                ensureNext();
                return foundNext != null;
            }

            @Override
            public Orbit next() {
                ensureNext();
                Orbit ret = foundNext;
                foundNext = null;
                return ret;
            }
        };
    }
}
