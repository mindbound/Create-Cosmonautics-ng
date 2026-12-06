package dev.devce.rocketnautics.network;

import com.mojang.datafixers.util.Either;
import dev.devce.rocketnautics.RocketNautics;
import dev.devce.rocketnautics.SkyDataHandler;
import dev.devce.rocketnautics.api.FreeMotionEntity;
import dev.devce.rocketnautics.api.orbit.ColorPalette;
import dev.devce.rocketnautics.client.DeepSpaceHandler;
import dev.devce.rocketnautics.client.SkyHandler;
import dev.devce.rocketnautics.client.render.spaceRenderer.UniverseHelper;
import dev.devce.rocketnautics.content.items.JetpackItem;
import dev.devce.rocketnautics.content.items.LegThrustersItem;
import dev.devce.rocketnautics.content.orbit.DeepSpaceData;
import dev.devce.rocketnautics.content.orbit.universe.CubePlanet;
import dev.devce.rocketnautics.content.orbit.universe.DeepSpaceTextureDefinition;
import dev.devce.rocketnautics.content.orbit.universe.UniverseDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public class NetworkHandler {
    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(RocketNautics.MODID).versioned("1.0");

        registrar.playToClient(
            FreeMotionSetupPayload.TYPE,
            FreeMotionSetupPayload.CODEC,
            (payload, context) -> context.enqueueWork(() -> handleFreeMotionSetup(context, payload))
        );

        registrar.playToServer(
            FreeMotionPayload.TYPE,
            FreeMotionPayload.CODEC,
            (payload, context) -> context.enqueueWork(() -> handleFreeMotionMovement(context, payload))
        );

        registrar.playToClient(
            FreeMotionSyncPayload.TYPE,
            FreeMotionSyncPayload.CODEC,
            (payload, context) -> context.enqueueWork(() -> handleFreeMotionClientSync(payload))
        );

        registrar.playToServer(
            JetpackTogglePayload.TYPE,
            JetpackTogglePayload.CODEC,
            (payload, context) -> context.enqueueWork(() -> JetpackItem.toggle((ServerPlayer) context.player()))
        );

        registrar.playToServer(
            DampenersTogglePayload.TYPE,
            DampenersTogglePayload.CODEC,
            (payload, context) -> context.enqueueWork(() -> LegThrustersItem.toggle((ServerPlayer) context.player()))
        );

        registrar.playToServer(
            PlanetMapRequestPayload.TYPE,
            PlanetMapRequestPayload.CODEC,
            (payload, context) -> context.enqueueWork(() -> handleMapRequest(context.player(), payload.powerSize()))
        );

        registrar.playToServer(
            SolarBurnPayload.TYPE,
            SolarBurnPayload.CODEC,
            (payload, context) -> context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer player) {
                    if (player.isScoping() && dev.devce.rocketnautics.api.orbit.DeepSpaceHelper.isDeepSpace(player.level())) {
                        player.igniteForSeconds(4);
                        player.hurt(player.damageSources().inFire(), 3.0f);
                    }
                }
            })
        );

        registrar.playToClient(
            PlanetMapPayload.TYPE,
            PlanetMapPayload.CODEC,
            (payload, context) -> context.enqueueWork(() -> handleMapData(payload.powerSize(), payload.centerX(), payload.centerZ(), payload.mapDataPosXPosZ(), payload.mapDataPosXNegZ(), payload.mapDataNegXPosZ(), payload.mapDataNegXNegZ()))
        );

        registrar.playToClient(
            ReentryHeatPayload.TYPE,
            ReentryHeatPayload.CODEC,
            (payload, context) -> context.enqueueWork(() -> handleHeatData(payload.x(), payload.y(), payload.z(), payload.intensity()))
        );

        registrar.playToClient(
            SeamlessTransitionPayload.TYPE,
            SeamlessTransitionPayload.CODEC,
            (payload, context) -> context.enqueueWork(() -> handleSeamlessTransition(payload.active()))
        );

        registrar.playToClient(
            DebugLogPayload.TYPE,
            DebugLogPayload.CODEC,
            (payload, context) -> context.enqueueWork(() -> dev.devce.rocketnautics.RocketNauticsClient.addLog(payload.message(), payload.color()))
        );

        registrar.playToServer(
                SputnikNodeSyncPayload.TYPE,
                SputnikNodeSyncPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> handleSputnikSync(context.player(), payload.pos(), payload.graphData()))
        );

        registrar.playToServer(
                dev.devce.rocketnautics.content.sputnik.network.SputnikOpenRequestPayload.TYPE,
                dev.devce.rocketnautics.content.sputnik.network.SputnikOpenRequestPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> handleSputnikOpenRequest(context.player(), payload.pos(), payload.legacyEditor()))
        );

        registrar.playToClient(
                dev.devce.rocketnautics.content.sputnik.network.SputnikProbeEditorPayload.TYPE,
                dev.devce.rocketnautics.content.sputnik.network.SputnikProbeEditorPayload.CODEC,
                (payload, context) -> context.enqueueWork(() ->
                        dev.devce.rocketnautics.client.ui.probe.ProbeEditorScreen.open(payload.pos(), payload.sputnikId(), payload.graph()))
        );

        registrar.playToServer(
                dev.devce.rocketnautics.content.sputnik.network.SputnikProbeSavePayload.TYPE,
                dev.devce.rocketnautics.content.sputnik.network.SputnikProbeSavePayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> handleSputnikProbeSave(context.player(), payload.pos(), payload.sputnikId(), payload.graph()))
        );

        registrar.playToClient(
                dev.devce.rocketnautics.content.sputnik.network.SputnikOpenClientPayload.TYPE,
                dev.devce.rocketnautics.content.sputnik.network.SputnikOpenClientPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> handleSputnikOpenClient(payload))
        );

        registrar.playToServer(
                dev.devce.rocketnautics.content.sputnik.network.SputnikRuntimeRequestPayload.TYPE,
                dev.devce.rocketnautics.content.sputnik.network.SputnikRuntimeRequestPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> handleSputnikRuntimeRequest(context.player(), payload.pos(), payload.probeGraph()))
        );

        registrar.playToClient(
                dev.devce.rocketnautics.content.sputnik.network.SputnikRuntimePayload.TYPE,
                dev.devce.rocketnautics.content.sputnik.network.SputnikRuntimePayload.CODEC,
                (payload, context) -> context.enqueueWork(() ->
                        dev.devce.rocketnautics.content.sputnik.network.SputnikRuntimeSnapshot.storeOnClient(payload.pos(), payload.outputs()))
        );

        registrar.playToServer(
                dev.devce.rocketnautics.content.sputnik.network.SputnikSaveGraphPayload.TYPE,
                dev.devce.rocketnautics.content.sputnik.network.SputnikSaveGraphPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> handleSputnikSaveGraph(context.player(), payload.pos(), payload.sputnikId(), payload.graphBytes()))
        );

        registrar.playToServer(
                PlanetRenderRequestPayload.TYPE,
                PlanetRenderRequestPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> handlePlanetRenderRequest(context.player(), payload.ids(), payload.powerScale()))
        );

        registrar.playToClient(
                PlanetRenderPayload.TYPE,
                PlanetRenderPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> handlePlanetRenderData(payload.id(), payload.renderData(), payload.powerSize()))
        );

        registrar.playToClient(
                UniverseDefinitionPayload.TYPE,
                UniverseDefinitionPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> handleUniverseDefinition(payload.definition()))
        );

        registrar.playToClient(
                DeepSpacePositionPayload.TYPE,
                DeepSpacePositionPayload.CODEC,
                (payload, context) -> context.enqueueWork(payload::handle)
        );

        registrar.playToClient(
                UniverseTimeSyncPayload.TYPE,
                UniverseTimeSyncPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> handleUniverseTime(payload.universeTicks(), payload.serverTickRate()))
        );

        registrar.playToClient(
                PlayAudioPayload.TYPE,
                PlayAudioPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> handlePlayAudio(payload))
        );

        registrar.playToServer(
                LimitWorldBorderPayload.TYPE,
                LimitWorldBorderPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> handleLimitWorldBorder(context.player()))
        );

    }

    private static void handleFreeMotionSetup(IPayloadContext context, FreeMotionSetupPayload payload) {
        if (context.player() instanceof FreeMotionEntity fme) {
            fme.set6DOFEnabled(payload.is6DOFEnabled());
            fme.setAmbulant(payload.isAmbulant());
            fme.setMovementAcceleration(payload.movementAcceleration());
            fme.setDampenerForce(payload.dampenerForce());
            if (!payload.is6DOFEnabled() && context.player() instanceof net.minecraft.world.entity.player.Player player) {
                player.setSwimming(false);
                player.setPose(net.minecraft.world.entity.Pose.STANDING);
            }
        }
    }

    private static void handleFreeMotionMovement(IPayloadContext context, FreeMotionPayload payload) {
        if (!(context.player() instanceof ServerPlayer player)) return;
        if (!(player instanceof FreeMotionEntity fme)) return;

        fme.setOrientation(payload.orientation());
        player.setDeltaMovement(new Vec3(payload.deltaMovement()));

        FreeMotionSyncPayload sync = new FreeMotionSyncPayload(
                player.getId(),
                fme.is6DOFEnabled(),
                fme.isAmbulant(),
                payload.orientation(),
                payload.thrustStrength()
        );

        for (ServerPlayer target : player.serverLevel().players()) {
            if (target == player) continue;
            PacketDistributor.sendToPlayer(target, sync);
        }
    }

    @net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)
    private static void handleFreeMotionClientSync(FreeMotionSyncPayload payload) {
        if (net.minecraft.client.Minecraft.getInstance().level == null) return;
        Entity entity = net.minecraft.client.Minecraft.getInstance().level.getEntity(payload.entityId());

        if (entity instanceof FreeMotionEntity fme) {
            fme.setOrientation(payload.orientation());
            fme.set6DOFEnabled(payload.freeMotionEnabled());
            fme.setAmbulant(payload.ambulant());
            if (!payload.freeMotionEnabled()) {
                entity.setSwimming(false);
                if (entity instanceof net.minecraft.world.entity.player.Player player) {
                    player.setPose(net.minecraft.world.entity.Pose.STANDING);
                }
            }
            dev.devce.rocketnautics.client.FreeMotionHandler.putThrustStrength(payload.entityId(), payload.thrustStrength());
        }
    }

    private static void handleLimitWorldBorder(net.minecraft.world.entity.player.Player player) {
        if (player.getServer() != null) {
            if (player.getServer().isSingleplayerOwner(player.getGameProfile()) || player.hasPermissions(2)) {
                player.getServer().execute(() -> {
                    player.level().getWorldBorder().setSize(40000);
                    player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("chat.rocketnautics.world_border_warning.success").withStyle(net.minecraft.ChatFormatting.GREEN));
                });
            } else {
                player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("chat.rocketnautics.world_border_warning.no_permission").withStyle(net.minecraft.ChatFormatting.RED));
            }
        }
    }

    private static void handleSputnikSync(net.minecraft.world.entity.player.Player player, net.minecraft.core.BlockPos pos, net.minecraft.nbt.CompoundTag graphData) {
        net.minecraft.world.level.Level foundLevel = findSputnikLevel(player, pos);
        if (foundLevel != null && foundLevel.getBlockEntity(pos) instanceof dev.devce.rocketnautics.content.blocks.SputnikBlockEntity sputnik) {
            sputnik.setChanged();
            foundLevel.sendBlockUpdated(pos, sputnik.getBlockState(), sputnik.getBlockState(), 3);
        }
    }

    private static void handleSputnikOpenRequest(net.minecraft.world.entity.player.Player player, net.minecraft.core.BlockPos pos, boolean legacyEditor) {
        if (!(player instanceof ServerPlayer serverPlayer)) return;
        net.minecraft.world.level.Level foundLevel = findSputnikLevel(player, pos);
        if (foundLevel != null && foundLevel.getBlockEntity(pos) instanceof dev.devce.rocketnautics.content.blocks.SputnikBlockEntity sputnik) {
            int spId = sputnik.getSputnikId();
            if (spId <= 0) {
                spId = dev.devce.rocketnautics.content.sputnik.storage.SputnikStorageManager.allocateId(serverPlayer.getServer());
                sputnik.setSputnikId(spId);
                sputnik.setChanged();
            }
            if (!legacyEditor) {
                // The LDLib2 editor, on the probe's graph from it; an empty graph when the probe has none yet.
                var runtime = sputnik.getProbeRuntime();
                byte[] probeBytes = runtime == null ? new byte[0]
                        : dev.devce.rocketnautics.content.sputnik.storage.SputnikStorageManager.compressProbeGraph(
                                runtime.graph().save(foundLevel.registryAccess()));
                PacketDistributor.sendToPlayer(serverPlayer, new dev.devce.rocketnautics.content.sputnik.network.SputnikProbeEditorPayload(pos, spId, probeBytes));
                return;
            }
            dev.devce.rocketnautics.content.sputnik.model.SputnikGraph graph = sputnik.getGraph();
            byte[] bytes = dev.devce.rocketnautics.content.sputnik.storage.SputnikStorageManager.serializeToGzip(graph);
            PacketDistributor.sendToPlayer(serverPlayer, new dev.devce.rocketnautics.content.sputnik.network.SputnikOpenClientPayload(pos, spId, bytes));
        }
    }

    /**
     * A graph from the LDLib2 probe editor. Refused when it doesn't load, or uses a node a probe doesn't offer
     * (a modified client could send any KilaGraph node, such as one that sets blocks). Saved as the server
     * re-serialises it, never as the client's bytes.
     */
    private static void handleSputnikProbeSave(net.minecraft.world.entity.player.Player player, net.minecraft.core.BlockPos pos, int sputnikId, byte[] graphBytes) {
        if (!(player instanceof ServerPlayer serverPlayer)) return;
        if (graphBytes.length > dev.devce.rocketnautics.content.sputnik.storage.SputnikStorageManager.MAX_PROBE_GRAPH_BYTES) return;
        var registries = serverPlayer.registryAccess();
        dev.devce.rocketnautics.content.sputnik.graph.ProbeGraph graph;
        try {
            graph = dev.devce.rocketnautics.content.sputnik.graph.ProbeGraph.load(registries,
                    dev.devce.rocketnautics.content.sputnik.storage.SputnikStorageManager.decompressProbeGraph(graphBytes));
        } catch (Exception e) {
            com.mojang.logging.LogUtils.getLogger().warn("Refused a Sputnik probe graph from {}: it does not load", player.getName().getString(), e);
            return;
        }
        if (!graph.usesOnlyProbeNodes()) {
            com.mojang.logging.LogUtils.getLogger().warn("Refused a Sputnik probe graph from {}: it uses nodes a probe does not offer", player.getName().getString());
            return;
        }

        // Same id rule as handleSputnikSaveGraph.
        int saveId = sputnikId;
        net.minecraft.world.level.Level foundLevel = findSputnikLevel(player, pos);
        dev.devce.rocketnautics.content.blocks.SputnikBlockEntity sputnik = null;
        if (foundLevel != null && foundLevel.getBlockEntity(pos) instanceof dev.devce.rocketnautics.content.blocks.SputnikBlockEntity be) {
            sputnik = be;
            if (be.getSputnikId() > 0) {
                saveId = be.getSputnikId();
            }
        }
        if (saveId <= 0) return;

        dev.devce.rocketnautics.content.sputnik.storage.SputnikStorageManager.saveProbeGraph(serverPlayer.getServer(), saveId, graph.save(registries));
        if (sputnik != null) {
            sputnik.setSputnikId(saveId);
            sputnik.setProbeGraph(graph);
            sputnik.setChanged();
        }
    }

    @net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)
    private static void handleSputnikOpenClient(dev.devce.rocketnautics.content.sputnik.network.SputnikOpenClientPayload payload) {
        dev.devce.rocketnautics.content.sputnik.model.SputnikGraph graph =
                dev.devce.rocketnautics.content.sputnik.storage.SputnikStorageManager.deserializeFromGzip(payload.graphBytes());
        net.minecraft.client.Minecraft.getInstance().setScreen(
                new dev.devce.rocketnautics.client.ui.imgui.SputnikImGuiScreen(payload.pos(), payload.sputnikId(), graph));
    }

    private static void handleSputnikSaveGraph(net.minecraft.world.entity.player.Player player, net.minecraft.core.BlockPos pos, int sputnikId, byte[] graphBytes) {
        if (!(player instanceof ServerPlayer serverPlayer)) return;
        dev.devce.rocketnautics.content.sputnik.model.SputnikGraph graph =
                dev.devce.rocketnautics.content.sputnik.storage.SputnikStorageManager.deserializeFromGzip(graphBytes);

        // Save under the probe's own id when it is loaded: the editor's id can be stale (the probe may have been
        // broken and re-placed, or its program copied to a new id, while the editor was open). Fall back to the
        // editor's id when the probe isn't loaded (say, its ship flew out of range): it gets the program back
        // from that file when it loads again.
        int saveId = sputnikId;
        net.minecraft.world.level.Level foundLevel = findSputnikLevel(player, pos);
        dev.devce.rocketnautics.content.blocks.SputnikBlockEntity sputnik = null;
        if (foundLevel != null && foundLevel.getBlockEntity(pos) instanceof dev.devce.rocketnautics.content.blocks.SputnikBlockEntity be) {
            sputnik = be;
            if (be.getSputnikId() > 0) {
                saveId = be.getSputnikId();
            }
        }
        if (saveId <= 0) return;

        dev.devce.rocketnautics.content.sputnik.storage.SputnikStorageManager.saveGraph(serverPlayer.getServer(), saveId, graph);
        if (sputnik != null) {
            sputnik.setSputnikId(saveId);
            sputnik.setGraph(graph);
            sputnik.setChanged();
        }
    }

    private static void handleSputnikRuntimeRequest(net.minecraft.world.entity.player.Player player, net.minecraft.core.BlockPos pos, boolean probeGraph) {
        if (!(player instanceof ServerPlayer serverPlayer)) return;
        // The player's own level only: this runs several times a second, and the editor is opened at the probe.
        if (player.level().getBlockEntity(pos) instanceof dev.devce.rocketnautics.content.blocks.SputnikBlockEntity sputnik
                && sputnik.getSputnikId() > 0) {
            if (probeGraph) {
                var runtime = sputnik.getProbeRuntime();
                PacketDistributor.sendToPlayer(serverPlayer, new dev.devce.rocketnautics.content.sputnik.network.SputnikRuntimePayload(
                        pos, sputnik.getSputnikId(), runtime != null ? runtime.captureLiveValues() : new net.minecraft.nbt.CompoundTag()));
                return;
            }
            PacketDistributor.sendToPlayer(serverPlayer, new dev.devce.rocketnautics.content.sputnik.network.SputnikRuntimePayload(
                    pos, sputnik.getSputnikId(),
                    dev.devce.rocketnautics.content.sputnik.network.SputnikRuntimeSnapshot.capture(sputnik.getGraph())));
        }
    }

    private static net.minecraft.world.level.Level findSputnikLevel(net.minecraft.world.entity.player.Player player, net.minecraft.core.BlockPos pos) {
        if (player.level().getBlockEntity(pos) instanceof dev.devce.rocketnautics.content.blocks.SputnikBlockEntity) {
            return player.level();
        }
        if (player.getServer() != null) {
            for (net.minecraft.server.level.ServerLevel serverLevel : player.getServer().getAllLevels()) {
                if (serverLevel.getBlockEntity(pos) instanceof dev.devce.rocketnautics.content.blocks.SputnikBlockEntity) {
                    return serverLevel;
                }
            }
        }
        return null;
    }

    @net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)
    private static void handleSeamlessTransition(boolean active) {
        if (active) {
            dev.devce.rocketnautics.RocketNauticsClient.startSeamlessTransition();
        } else {
            dev.devce.rocketnautics.RocketNauticsClient.endSeamlessTransition();
        }
    }

    private static void handleMapRequest(net.minecraft.world.entity.player.Player rawPlayer, int powerSize) {
        if (!(rawPlayer instanceof ServerPlayer player)) return;
        ServerLevel level = player.serverLevel();

        
        CompletableFuture.runAsync(() -> {
            SkyDataHandler handler = SkyDataHandler.getHandlerForLevel(level);
            PlanetMapPayload payload = handler.getRenderDataAtScaleAndPosition(powerSize, player.getBlockX(), player.getBlockZ());
            
            level.getServer().execute(() -> {
                PacketDistributor.sendToPlayer(player, payload);
            });
        });
    }

    @net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)
    private static void handleMapData(int powerSize, int centerX, int centerZ, ColorPalette mapDataPosXPosZ, ColorPalette mapDataPosXNegZ, ColorPalette mapDataNegXPosZ, ColorPalette mapDataNegXNegZ) {
        SkyHandler.updatePlanetTexture(powerSize, centerX, centerZ, mapDataPosXPosZ, mapDataPosXNegZ, mapDataNegXPosZ, mapDataNegXNegZ);
    }

    @net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)
    private static void handleHeatData(double x, double y, double z, float intensity) {
        dev.devce.rocketnautics.client.HeatClientHandler.updateHeat(x, y, z, intensity);
    }

    private static void handlePlanetRenderRequest(net.minecraft.world.entity.player.Player rawPlayer, int[] ids, int powerSize) {
        if (!(rawPlayer instanceof ServerPlayer player)) return;
        ServerLevel level = player.serverLevel();

        CompletableFuture.runAsync(() -> {
            DeepSpaceData data = DeepSpaceData.getInstance(level.getServer());
            UniverseDefinition def = data.getUniverse();
            for (int id : ids) {
                CubePlanet planet = def.getPlanetById(id);
                // computing the render data may take time, so we dispatch in separate packets.
                // would it be better to send a single large packet after loading everything?
                Either<ColorPalette, ResourceLocation> send;
                if (planet == null) {
                    send = Either.right(ResourceLocation.withDefaultNamespace("missingno"));
                } else if (planet.textureDefinition() instanceof DeepSpaceTextureDefinition.ResourceLocationDriven(
                        ResourceLocation texture
                )) {
                    send = Either.right(texture);
                } else {
                    send = Either.left(planet.getRenderData(level.getServer(), powerSize));
                }
                PlanetRenderPayload payload = new PlanetRenderPayload(id, send, powerSize);
                level.getServer().execute(() -> PacketDistributor.sendToPlayer(player, payload));
            }
        });
    }

    @net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)
    private static void handlePlanetRenderData(int id, Either<ColorPalette, ResourceLocation> renderData, int powerSize) {
        DeepSpaceHandler.receiveRenderData(id, renderData, powerSize);
    }

    @net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)
    private static void handleUniverseDefinition(UniverseDefinition definition) {
        DeepSpaceHandler.receiveUniverse(definition);
        UniverseHelper.receiveUniverse(definition);
    }

    @net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)
    private static void handleUniverseTime(long universeTicks, float serverTickRate) {
        DeepSpaceHandler.receiveUniverseTime(universeTicks, serverTickRate);
        UniverseHelper.receiveUniverseTime(universeTicks, serverTickRate);
    }

    @net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)
    private static void handlePlayAudio(PlayAudioPayload payload) {
        dev.devce.rocketnautics.client.ClientSynthAudio.play(payload);
    }

    public static void sendPlayAudio(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, double frequency, double endFrequency, double volume, double duration, String waveform, double attack, double decay, double sustain, double release, double dutyCycle, double fmFreq, double fmDepth, double lfoFreq, double lfoDepth, String harmonics, String formula) {
        if (level instanceof ServerLevel serverLevel) {
            PlayAudioPayload payload = new PlayAudioPayload(pos, frequency, endFrequency, volume, duration, waveform, attack, decay, sustain, release, dutyCycle, fmFreq, fmDepth, lfoFreq, lfoDepth, harmonics, formula);
            PacketDistributor.sendToPlayersNear(serverLevel, null, pos.getX(), pos.getY(), pos.getZ(), 64.0, payload);
        }
    }

}
