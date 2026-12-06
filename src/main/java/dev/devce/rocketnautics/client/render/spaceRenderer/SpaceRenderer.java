package dev.devce.rocketnautics.client.render.spaceRenderer;

import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.Pair;
import dev.devce.rocketnautics.RocketConfig;
import dev.devce.rocketnautics.RocketNautics;
import dev.devce.rocketnautics.api.orbit.DeepSpaceHelper;
import dev.devce.rocketnautics.client.ClientUniverse;
import dev.devce.rocketnautics.content.RocketDimensions;
import dev.devce.rocketnautics.content.orbit.DeepSpaceData;
import dev.devce.rocketnautics.content.orbit.universe.CubePlanet;
import dev.devce.rocketnautics.content.orbit.universe.UniverseDefinition;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.hipparchus.geometry.euclidean.threed.Rotation;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.orekit.time.AbsoluteDate;
import org.orekit.utils.TimeStampedPVCoordinates;

@EventBusSubscriber(modid = RocketNautics.MODID, value = Dist.CLIENT)
public final class SpaceRenderer {

    // HIGH: on a planet the Modern sky goes down before SkyHandler's high-altitude view, whose ground map belongs on
    // top of it.
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRenderLevelStage(RenderLevelStageEvent e) {
        boolean isModern = RocketConfig.CLIENT.skyRenderingSystem.get() == RocketConfig.SkyRenderingSystem.MODERN;
        if (!isModern) return;

        // The instance box's forcefield goes after terrain, ships and weather, as Legacy's does since upstream's
        // 775303b ("Fix render order of deep space instance box"): drawn at AFTER_SKY, everything drawn later covered it.
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_WEATHER) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null && mc.level.dimension() == RocketDimensions.DEEP_SPACE) {
                PoseStack ps = e.getPoseStack();
                ps.pushPose();
                IBRenderer.render(ps, e.getCamera().getPosition());
                ps.popPose();
            }
            return;
        }

        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || ClientUniverse.getUniverse() == null) return;

        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(true);
        PoseStack ps = e.getPoseStack();

        if (mc.level.dimension() == RocketDimensions.DEEP_SPACE) {
            if (!ClientUniverse.hasReceivedPosition()) return;
            AbsoluteDate date = ClientUniverse.getRenderDate(partial);
            Vec3 pos = e.getCamera().getPosition();
            VoxelShape box = DeepSpaceData.getBoxForPosition(pos);
            if (!box.bounds().contains(pos)) return;

            ps.pushPose();
            ps.mulPose(e.getModelViewMatrix()); // AFTER_SKY renders before the model view matrix is normally applied
            UniverseRenderer.render(null, ps,
                    e.getPartialTick().getGameTimeDeltaTicks(), partial,
                    ClientUniverse.getReceivedPosition().getPosition(date),
                    ClientUniverse.getReceivedPosition().getFrame(),
                    date, e.getCamera());
            ps.popPose();
            return;
        }

        SurfaceSky surface = surfaceSky(mc.level, e.getCamera().getPosition(), partial);
        if (surface == null) return;

        ps.pushPose();
        ps.mulPose(e.getModelViewMatrix());
        UniverseRenderer.render(surface.planet(), ps, partial,
                surface.position().getPosition(), surface.planet().orekitFrame(),
                surface.date(), e.getCamera(), surface.skyRotation(), surface.skyRotation());
        ps.popPose();
    }

    /**
     * The sky seen from a planet's surface.
     *
     * @param position    where the camera is, in the planet's frame
     * @param skyRotation turns the planet frame's axes into world axes at this spot; also turns the star field
     */
    public record SurfaceSky(CubePlanet planet, AbsoluteDate date, TimeStampedPVCoordinates position, Quaternionf skyRotation) {}

    /**
     * Under the Modern sky of an airless world the fog (and the clear colour behind the sky) is black, as in deep
     * space: vanilla mixes the biome's sky colour into the fog, which turned far terrain grey against a black sky.
     */
    @SubscribeEvent
    public static void onComputeFogColor(ViewportEvent.ComputeFogColor e) {
        if (drawsSurfaceSky(e.getCamera().getEntity().level())) {
            e.setRed(0);
            e.setGreen(0);
            e.setBlue(0);
        }
    }

    /**
     * Whether the Modern sky draws the universe in this level: a planet's dimension whose universe data asks for it
     * ({@code render_universe_in_dimension}) and that has no vanilla sky of its own (sky type NONE, such as the moon).
     * A dimension with a vanilla sky (the overworld) keeps that sky for now: its clock runs apart from the universe's.
     */
    public static boolean drawsSurfaceSky(Level level) {
        if (RocketConfig.CLIENT.skyRenderingSystem.get() != RocketConfig.SkyRenderingSystem.MODERN) return false;
        if (DeepSpaceHelper.isDeepSpace(level) || !(level instanceof ClientLevel clientLevel)) return false;
        if (clientLevel.effects().skyType() != DimensionSpecialEffects.SkyType.NONE) return false;
        UniverseDefinition universe = ClientUniverse.getUniverse();
        if (universe == null) return false;
        CubePlanet planet = universe.getPlanetByDimension(level.dimension());
        return planet != null && planet.linkedDimension() != null && planet.linkedDimension().renderUniverseInDimension();
    }

    /**
     * Where the sky is seen from on a planet, worked out on the client from the camera's block position: the server
     * sends a universe position only in deep space (upstream switched this branch off "until universe data sync is
     * fixed on planet surfaces"). Null when this level gets no Modern sky.
     */
    public static @Nullable SurfaceSky surfaceSky(Level level, Vec3 camera, float partial) {
        if (!drawsSurfaceSky(level)) return null;
        CubePlanet planet = ClientUniverse.getUniverse().getPlanetByDimension(level.dimension());

        // The universe's date where the level's clock follows it (the moon); otherwise the level's own clock, so the
        // sky agrees with its day and night, as Legacy's planet view did.
        AbsoluteDate date = DeepSpaceHelper.shouldOverrideLevelTime(level) ? ClientUniverse.getPredictedUniverseDate(partial) : null;
        if (date == null) date = new AbsoluteDate(DeepSpaceHelper.EPOCH, (level.getDayTime() + partial) * 0.05);

        Pair<TimeStampedPVCoordinates, Rotation> global = DeepSpaceHelper.localPositionToGlobalPositionAndRotation(
                new Vector3d(camera.x, camera.y, camera.z), null, level, planet, date);
        // That rotation takes block axes into the planet's frame; the sky needs the way back.
        Quaternionf skyRotation = DeepSpaceHelper.adapt(global.second()).get(new Quaternionf()).conjugate();
        return new SurfaceSky(planet, date, global.first(), skyRotation);
    }
}
