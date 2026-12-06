package dev.devce.rocketnautics.client.render.spaceRenderer;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.devce.rocketnautics.RocketConfig;
import dev.devce.rocketnautics.RocketNautics;
import dev.devce.rocketnautics.client.ClientUniverse;
import dev.devce.rocketnautics.content.RocketDimensions;
import dev.devce.rocketnautics.content.orbit.DeepSpaceData;
import dev.devce.rocketnautics.content.orbit.universe.CubePlanet;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.orekit.time.AbsoluteDate;

@EventBusSubscriber(modid = RocketNautics.MODID, value = Dist.CLIENT)
public final class SpaceRenderer {

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent e) {
        boolean isModern = dev.devce.rocketnautics.RocketConfig.CLIENT.skyRenderingSystem.get() == dev.devce.rocketnautics.RocketConfig.SkyRenderingSystem.MODERN;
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
        if (!ClientUniverse.hasReceivedPosition() || ClientUniverse.getUniverse() == null) return;

        Minecraft mc = Minecraft.getInstance();

        if (mc.level == null) return;
        ResourceKey<Level> dimension = mc.level.dimension();

        if (dimension == RocketDimensions.DEEP_SPACE || RocketConfig.CLIENT.enableCustomSky.get()) {
            float partial = e.getPartialTick().getGameTimeDeltaPartialTick(true);
            AbsoluteDate date = ClientUniverse.getRenderDate(partial);

            PoseStack ps = e.getPoseStack();

            ps.pushPose();
            ps.mulPose(e.getModelViewMatrix()); // AFTER_SKY renders before the model view matrix is normally applied

            if (dimension == RocketDimensions.DEEP_SPACE) {
                Vec3 pos = e.getCamera().getPosition();
                VoxelShape box = DeepSpaceData.getBoxForPosition(pos);

                if (box.bounds().contains(pos))
                    UniverseRenderer.render(null, ps,
                            e.getPartialTick().getGameTimeDeltaTicks(), partial,
                            ClientUniverse.getReceivedPosition().getPosition(date),
                            ClientUniverse.getReceivedPosition().getFrame(),
                            date, e.getCamera());
            } else {
                // temporary block until universe data sync is fixed on planet surfaces
                if (true) return;

                CubePlanet planet = ClientUniverse.getUniverse().getPlanets().stream()
                        .filter(p -> {
                            if (p.linkedDimension() == null) return false;
                            return p.linkedDimension().key() == dimension;
                        })
                        .findFirst()
                        .orElse(null);

                UniverseRenderer.render(planet, ps,
                        e.getPartialTick().getGameTimeDeltaTicks(), partial,
                        ClientUniverse.getReceivedPosition().getPosition(date),
                        ClientUniverse.getReceivedPosition().getFrame(),
                        date, e.getCamera());
            }

            ps.popPose();
        }
    }
}
