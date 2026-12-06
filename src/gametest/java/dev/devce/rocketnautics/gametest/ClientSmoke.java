package dev.devce.rocketnautics.gametest;

import com.lowdragmc.kilagraph.blueprint.nodes.math.AddNode;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.Node;
import com.lowdragmc.lowdraglib2.nodegraphtookit.editor.GraphEditorView;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.command.ElementRenameColorCommands;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.itemlibrary.GraphNodeCreationData;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.SpawnFlags;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.graph.CustomGraphModelImpl;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.graph.GraphModel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.ICustomNodeModel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.NodeModel;
import com.mojang.logging.LogUtils;
import dev.devce.rocketnautics.RocketConfig;
import dev.devce.rocketnautics.client.ClientUniverse;
import dev.devce.rocketnautics.client.ui.probe.ProbeEditorScreen;
import dev.devce.rocketnautics.content.RocketDimensions;
import dev.devce.rocketnautics.content.blocks.SputnikBlockEntity;
import dev.devce.rocketnautics.content.blocks.mfd.cartridge.CartridgeManager;
import dev.devce.rocketnautics.content.blocks.mfd.cartridge.ui.MFDCartridgeEditorScreen;
import dev.devce.rocketnautics.content.sputnik.graph.node.AltitudeNode;
import dev.devce.rocketnautics.content.sputnik.graph.node.AttitudeNode;
import dev.devce.rocketnautics.content.sputnik.graph.node.GyrodyneNode;
import dev.devce.rocketnautics.client.ui.probe.ProbeGraphView;
import dev.devce.rocketnautics.client.ui.probe.ProbePins;
import dev.devce.rocketnautics.content.sputnik.graph.node.CommsReceiveNode;
import dev.devce.rocketnautics.content.sputnik.graph.node.RedstoneLinkReceiveNode;
import dev.devce.rocketnautics.content.sputnik.graph.node.RedstoneLinkSendNode;
import dev.devce.rocketnautics.content.sputnik.graph.node.SputnikLinkNode;
import dev.devce.rocketnautics.content.sputnik.graph.node.DisplayNode;
import dev.devce.rocketnautics.content.sputnik.network.SputnikOpenRequestPayload;
import dev.devce.rocketnautics.content.sputnik.storage.SputnikStorageManager;
import dev.devce.rocketnautics.registry.RocketBlocks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.item.Items;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.BackupConfirmScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector2f;
import org.slf4j.Logger;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Dev-only client smoke test of the Sputnik probe's LDLib2 editor, through the real packets and screen: places a
 * probe next to the player, opens the editor, builds Altitude + 1 into a Display named "Altitude plus one", closes
 * it (which saves), checks the probe runs the graph, then reopens it and checks the name and the live values.
 * Then the MFD cartridge studio, then the deep-space sky: orbit the overworld and photograph it with the Modern and
 * the Legacy sky renderer. Last a sky tour: the Modern lens flare (the sun ahead, off-centre, off-screen and behind,
 * around the overworld and around the sun), the HDR sky buffer, the overworld's own texture against the baked one,
 * ghasts in front of the planet, the instance box's forcefield, the Modern sky's per-planet GPU resources across a
 * new universe, Create: Atmospherics' sky events in deep space and the overworld when that mod is in the run's mods
 * folder, culling near the gas giant, the sky from the moon's surface, Veil's active post pipelines on a planet, and
 * the End's sky.
 * Screenshots go to the run's screenshots folder, the verdict to smoke-result.txt. Runs only with
 * {@code -Drocketnautics.clientSmoke=true}, in a singleplayer world ({@code ./gradlew runClientSmoke}).
 */
@EventBusSubscriber(modid = "rocketnautics_gametest", value = Dist.CLIENT)
public final class ClientSmoke {

    private static final boolean ENABLED = Boolean.getBoolean("rocketnautics.clientSmoke");
    private static final Logger LOG = LogUtils.getLogger();
    private static final String LABEL = "smoke";
    private static final String NAME = "Altitude plus one";

    private static volatile BlockPos probePos;
    private static int step;
    private static int wait;
    private static int deadline;
    private static boolean done;
    private static boolean skyShotPending;
    private static final List<String> failures = new ArrayList<>();
    private static final List<String> notes = new ArrayList<>();

    private ClientSmoke() {}

    @SubscribeEvent
    static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!ENABLED) return;
        var player = event.getEntity();
        var pos = player.blockPosition().offset(2, 0, 0);
        player.level().setBlock(pos, RocketBlocks.SPUTNIK.get().defaultBlockState(), 3);
        probePos = pos;
        LOG.info("SMOKE placed a probe at {}", pos);
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        if (!ENABLED || done) return;
        var mc = Minecraft.getInstance();
        if (mc.screen instanceof BackupConfirmScreen confirm) {
            // The game-test world has experimental features on: load it without a backup.
            for (var child : confirm.children()) {
                if (child instanceof Button button && button.getMessage().getContents() instanceof TranslatableContents key
                        && key.getKey().equals("selectWorld.backupJoinSkipButton")) {
                    button.onPress();
                    return;
                }
            }
        }
        if (mc.player == null || probePos == null) return;
        if (wait > 0) {
            wait--;
            return;
        }
        try {
            advance(mc);
        } catch (Throwable t) {
            LOG.error("SMOKE step {} threw", step, t);
            failures.add("step " + step + " threw " + t);
            finish(mc);
        }
    }

    private static void advance(Minecraft mc) throws Exception {
        switch (step) {
            case 0 -> { // let the chunk and the probe's block entity reach the client
                step = 1;
                wait = 60;
            }
            case 1, 7 -> {
                PacketDistributor.sendToServer(new SputnikOpenRequestPayload(probePos));
                step++;
                deadline = 200;
            }
            case 2, 8 -> {
                if (mc.screen instanceof ProbeEditorScreen) {
                    step++;
                    wait = 60;
                } else if (--deadline <= 0) {
                    failures.add("the editor did not open (screen: " + mc.screen + ")");
                    finish(mc);
                }
            }
            case 3 -> {
                shot(mc, "smoke_1_new_editor");
                var editor = editor(mc);
                notes.add("new probe opens with " + editor.getGraph().graphModel.getNodeModels().size() + " nodes");
                var model = editor.getGraph().graphModel;
                var altitude = addNode(model, AltitudeNode.class, 0, 0);
                var add = addNode(model, AddNode.class, 220, 0);
                var display = addNode(model, DisplayNode.class, 440, 0);
                // The sensors and actuators render too. A gyrodyne with ID -1 does nothing and shows no values.
                addNode(model, AttitudeNode.class, 0, 140);
                addNode(model, GyrodyneNode.class, 220, 140);
                // Wireless: frequency items need an item picker; a Sputnik Link with ID 0 shows no values.
                addNode(model, SputnikLinkNode.class, 440, 140);
                addNode(model, CommsReceiveNode.class, 0, 300);
                var linkReceive = addNode(model, RedstoneLinkReceiveNode.class, 220, 300);
                linkReceive.getInputConstantsById().get("first").setValue(Items.DIAMOND);
                addNode(model, RedstoneLinkSendNode.class, 440, 300);
                add.getInputConstantsById().get("in2").setValue(1f);
                for (var option : display.getNodeOptions()) {
                    if (option.id.equals("label")) display.getInputConstantsById().get(option.portModel.getUniqueName()).setValue(LABEL);
                }
                display.defineNode();
                model.createWire(add.getInputsById().get("in1"), altitude.getOutputsById().get("altitude"));
                model.createWire(display.getInputsById().get("value"), add.getOutputsById().get("out"));
                editor.getCurrentView().rebuildGraphUI();
                // Renamed the way a double-click on the title does it.
                notes.add("Display renamable: " + display.isRenamable());
                editor.getCurrentView().dispatchCommand(new ElementRenameColorCommands.RenameElementCommand(display, NAME));
                step = 4;
                wait = 20;
            }
            case 4 -> {
                var display = find(editor(mc).getGraph().graphModel, DisplayNode.class);
                check(NAME.equals(display.getTitle().getString()), "title right after the rename: " + display.getTitle().getString());
                shot(mc, "smoke_2_edited");
                mc.setScreen(null); // closing saves
                step = 5;
                wait = 40;
            }
            case 5 -> {
                var server = mc.getSingleplayerServer();
                String verdict = server.submit(() -> {
                    var level = server.getPlayerList().getPlayers().get(0).serverLevel();
                    if (!(level.getBlockEntity(probePos) instanceof SputnikBlockEntity probe)) return "no probe";
                    if (probe.getProbeRuntime() == null) return "the probe has no graph after the close";
                    if (SputnikStorageManager.loadProbeGraph(server, probe.getSputnikId()) == null) return "no probe_graph.nbt saved";
                    String shown = probe.getDisplayBridge().get(LABEL);
                    if (shown == null) return "the display wrote nothing under '" + LABEL + "'";
                    double expected = probe.getAltitude() + 1;
                    return Math.abs(Double.parseDouble(shown) - expected) < 0.01 ? "ok " + shown
                            : "display shows " + shown + ", expected " + expected;
                }).get(10, TimeUnit.SECONDS);
                check(verdict.startsWith("ok"), "server after save: " + verdict);
                step = 7;
                wait = 10;
            }
            case 9 -> {
                var editor = editor(mc);
                var display = find(editor.getGraph().graphModel, DisplayNode.class);
                check(display != null, "the reopened graph has its Display node");
                if (display != null) {
                    check(NAME.equals(display.getTitle().getString()), "title after reopening: " + display.getTitle().getString());
                    check(display.isRenamable(), "the reopened Display is renamable");
                }
                var linkReceive = find(editor.getGraph().graphModel, RedstoneLinkReceiveNode.class);
                check(linkReceive != null && linkReceive.getInputConstantsById().get("first").getValue() == Items.DIAMOND,
                        "Redstone Link Receive keeps its frequency item: "
                                + (linkReceive == null ? "no node" : linkReceive.getInputConstantsById().get("first").getValue()));
                long live = editor.getCurrentView().select(".rocketnautics_live_value", UIElement.class).count();
                // Altitude, Add, Display; Attitude's 4; Comms Receive's 3; Redstone Link Receive's 2.
                check(live >= 3 + 4 + 3 + 2, "live value labels in the reopened editor: " + live);
                shot(mc, "smoke_3_reopened_live");
                step = 10;
                wait = 10;
            }
            case 10 -> {
                // Pinned nodes: right-click menu on a selected Display pins its type; Add Node then lists it first.
                var view = (ProbeGraphView) editor(mc).getCurrentView();
                if (ProbePins.isPinned("sputnik_display")) ProbePins.toggle("sputnik_display");
                view.clearAllSelected();
                view.addSelected(find(editor(mc).getGraph().graphModel, DisplayNode.class));
                var pin = menuLeaf(view, "Pin Display");
                check(pin != null, "the menu on a selected Display offers to pin it");
                if (pin != null) pin.getContent().run();
                check(ProbePins.isPinned("sputnik_display"), "Display is pinned after the menu entry");
                view.clearAllSelected();
                view.menuAt(300, 200);
                view.itemLibrary.show(300, 120, item -> {});
                step = 11;
                wait = 20;
            }
            case 11 -> {
                var view = (ProbeGraphView) editor(mc).getCurrentView();
                shot(mc, "smoke_4_pinned");
                var root = view.itemLibrary.recommendationTree.getRoot();
                var pinned = root == null ? java.util.List.<String>of() : root.getChildren().stream()
                        .map(node -> node.getKey().getDisplayName().getString()).toList();
                check(pinned.equals(java.util.List.of("Display")), "Add Node's pinned section: " + pinned);
                view.itemLibrary.hide();
                view.addSelected(find(editor(mc).getGraph().graphModel, DisplayNode.class));
                var unpin = menuLeaf(view, "Unpin Display");
                check(unpin != null, "the menu on a pinned Display offers to unpin it");
                if (unpin != null) unpin.getContent().run();
                check(!ProbePins.isPinned("sputnik_display"), "Display is unpinned after the menu entry");
                step = 12;
                wait = 5;
            }
            case 12 -> {
                // The MFD cartridge studio (LDLib2): open a cartridge with main.lua and a module.
                mc.setScreen(null);
                var dir = CartridgeManager.getCartridgeDir(CARTRIDGE);
                java.nio.file.Files.createDirectories(dir.resolve("lib"));
                java.nio.file.Files.writeString(dir.resolve("main.lua"), MAIN_LUA);
                java.nio.file.Files.writeString(dir.resolve("lib/util.lua"), "local M = {}\nfunction M.twice(x) return 2 * x end\nreturn M\n");
                mc.setScreen(new MFDCartridgeEditorScreen(CARTRIDGE, net.minecraft.world.InteractionHand.MAIN_HAND));
                step = 13;
                wait = 20;
            }
            case 13 -> {
                shot(mc, "smoke_5_cartridge_studio");
                var studio = (MFDCartridgeEditorScreen) mc.screen;
                java.util.List<?> open = studioField(studio, "openFiles");
                check(open.size() == 1, "the studio opens main.lua by itself (open files: " + open.size() + ")");
                var editor = (com.lowdragmc.lowdraglib2.gui.ui.elements.codeeditor.CodeEditor) field(open.getFirst(), "editor");
                var tab = (com.lowdragmc.lowdraglib2.gui.ui.elements.Tab) field(open.getFirst(), "tab");
                check(String.join("\n", editor.getValue()).equals(MAIN_LUA.stripTrailing()) || String.join("\n", editor.getValue()).equals(MAIN_LUA),
                        "the code editor shows main.lua");
                check(editor.getLanguage() != null && "Lua".equals(editor.getLanguage().getName()), "main.lua is highlighted as Lua");
                editor.setValue((MAIN_LUA + "-- edited\n").split("\n", -1), true);
                check(tab.text.getText().getString().endsWith("*"), "a changed file's tab shows * (" + tab.text.getText().getString() + ")");
                editor.focus();
                studio.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_S, 0, org.lwjgl.glfw.GLFW.GLFW_MOD_CONTROL);
                var onDisk = java.nio.file.Files.readString(CartridgeManager.getCartridgeDir(CARTRIDGE).resolve("main.lua"));
                check(onDisk.contains("-- edited"), "Ctrl+S saves the open file");
                check(!tab.text.getText().getString().endsWith("*"), "the tab loses its * once saved");

                var prompt = (com.lowdragmc.lowdraglib2.gui.ui.elements.TextField) field(studio, "prompt");
                prompt.focus();
                prompt.setText("require('lib.util').twice(21)", false);
                studio.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER, 0, 0);
                check(lastConsoleLine(studio).contains("= 42"), "the prompt runs Lua with the cartridge's require: " + lastConsoleLine(studio));
                prompt.focus();
                prompt.setText("os.execute", false);
                studio.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER, 0, 0);
                check(lastConsoleLine(studio).contains("= nil"), "the prompt is sandboxed (os.execute: " + lastConsoleLine(studio) + ")");

                editor.focus();
                editor.setValue(new String[] {"function (", "end"}, true);
                studio.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_F5, 0, 0);
                check(lastConsoleLine(studio).contains("[ERROR]"), "F5 reports a syntax error: " + lastConsoleLine(studio));
                editor.setValue((MAIN_LUA + "-- closed\n").split("\n", -1), true);
                var show = MFDCartridgeEditorScreen.class.getDeclaredMethod("showProperties");
                show.setAccessible(true);
                show.invoke(studio);
                step = 14;
                wait = 10;
            }
            case 14 -> {
                shot(mc, "smoke_6_cartridge_properties");
                mc.setScreen(null);
                var onDisk = java.nio.file.Files.readString(CartridgeManager.getCartridgeDir(CARTRIDGE).resolve("main.lua"));
                check(onDisk.contains("-- closed"), "closing the studio saves changed files");
                step = 15;
                wait = 20;
            }
            // The sky: orbit the overworld, then photograph three directions with each sky mode (screenshots
            // sky_modern_0..2 and sky_legacy_0..2). Nothing is checked about the pictures themselves.
            case 15 -> {
                var server = mc.getSingleplayerServer();
                var player = server.getPlayerList().getPlayer(mc.player.getUUID());
                server.execute(() -> server.getCommands().performPrefixedCommand(
                        server.createCommandSourceStack().withEntity(player).withPermission(4), "cosmo orbit overworld"));
                step = 16;
                deadline = 1200;
            }
            case 16 -> {
                if (mc.level.dimension() == RocketDimensions.DEEP_SPACE && ClientUniverse.hasReceivedPosition()) {
                    check(true, "in deep space with a position from the server");
                    RocketConfig.CLIENT.skyRenderingSystem.set(RocketConfig.SkyRenderingSystem.MODERN);
                    step = 17;
                    wait = 200;
                } else if (--deadline <= 0) {
                    check(false, "reached deep space (in " + mc.level.dimension().location() + ")");
                    finish(mc);
                }
            }
            case 17, 18, 19, 20, 21, 22 -> {
                int shotIndex = step - 17;
                boolean legacy = shotIndex >= 3;
                if (skyShotPending) {
                    shot(mc, "sky_" + (legacy ? "legacy" : "modern") + "_" + shotIndex % 3);
                    skyShotPending = false;
                    step++;
                    if (step == 20) {
                        RocketConfig.CLIENT.skyRenderingSystem.set(RocketConfig.SkyRenderingSystem.LEGACY);
                        wait = 60;
                    } else if (step == 23) {
                        RocketConfig.CLIENT.skyRenderingSystem.set(RocketConfig.SkyRenderingSystem.MODERN);
                        buildTour();
                        wait = 20;
                    }
                    return;
                }
                float[] look = SKY_LOOKS[shotIndex % 3];
                mc.player.setXRot(look[0]);
                mc.player.setYRot(look[1]);
                skyShotPending = true;
                wait = 40;
            }
            // The sky tour (buildTour): the lens flare, the HDR buffer, planet textures, things in front of a planet, the
            // forcefield, GPU resources across a new universe, Create: Atmospherics' sky events if it is installed,
            // culling, the moon's sky, Veil's post pipelines on a planet, then the End's sky.
            case 23 -> {
                if (tourIndex >= TOUR.size()) {
                    mc.options.hideGui = false;
                    finish(mc);
                    return;
                }
                int next = TOUR.get(tourIndex).run(mc);
                if (next >= 0) {
                    tourIndex++;
                    deadline = 2400;
                    wait = next;
                } else if (--deadline <= 0) {
                    check(false, "sky tour step " + tourIndex + " timed out");
                    mc.options.hideGui = false;
                    finish(mc);
                }
            }
            default -> {
            }
        }
    }

    /** One step of the sky tour: returns the ticks to wait before the next one, or -1 to be asked again next tick. */
    private interface TourStep {
        int run(Minecraft mc);
    }

    private static final List<TourStep> TOUR = new ArrayList<>();
    private static int tourIndex;

    /** Runs a command on the integrated server as the player, with permission level 4. */
    private static void command(Minecraft mc, String command) {
        var server = mc.getSingleplayerServer();
        var uuid = mc.player.getUUID();
        server.execute(() -> {
            var player = server.getPlayerList().getPlayer(uuid);
            server.getCommands().performPrefixedCommand(
                    server.createCommandSourceStack().withEntity(player).withPosition(player.position())
                            .withLevel(player.serverLevel()).withPermission(4), command);
        });
    }

    private static void commands(String... commands) {
        TOUR.add(mc -> {
            for (String c : commands) command(mc, c);
            return 20;
        });
    }

    /** Waits until the client is in the dimension. */
    private static void arriveIn(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {
        TOUR.add(mc -> mc.level.dimension() == dimension ? 60 : -1);
    }

    /** Waits until a {@code /tick sprint} has run out. */
    private static void sprintDone() {
        TOUR.add(mc -> mc.getSingleplayerServer().tickRateManager().isSprinting() ? -1 : 40);
    }

    /** Screenshots name_0.., one per pitch/yaw pair, with the GUI hidden. */
    private static void shots(String name, float[]... looks) {
        for (int i = 0; i < looks.length; i++) {
            float[] look = looks[i];
            String file = name + "_" + i;
            TOUR.add(mc -> {
                mc.options.hideGui = true;
                mc.player.setXRot(look[0]);
                mc.player.setYRot(look[1]);
                return 40;
            });
            TOUR.add(mc -> {
                shot(mc, file);
                return 5;
            });
        }
    }

    /** Camera offsets from the sun for flareShots, {pitch, yaw} in degrees: the sun ahead, left, lower right, off-screen (60), behind (150). */
    private static final float[][] FLARE_OFFSETS = {{0, 0}, {0, 20}, {-10, -25}, {0, 60}, {0, 150}};

    /**
     * Points the camera at the sun plus each of FLARE_OFFSETS and takes name_0... The sun's direction is the one the
     * Modern renderer draws it in (UniverseRenderer: -posInMyFrame); the flare's is the light position StarRenderer
     * hands the flare (the star's position in our orbit's frame, taken as a world position).
     */
    private static void flareShots(String name) {
        for (int i = 0; i < FLARE_OFFSETS.length; i++) {
            aimAtSun(name + "_" + i, FLARE_OFFSETS[i]);
            if (i == 0) hdrCheck(name + "_0, the sun ahead");
        }
        // The same aims with Legacy, which draws the sun with the pose stack (no Veil, no flare).
        skyMode(RocketConfig.SkyRenderingSystem.LEGACY);
        for (int i = 0; i < 2; i++) {
            aimAtSun(name + "_legacy_" + i, FLARE_OFFSETS[i]);
        }
        skyMode(RocketConfig.SkyRenderingSystem.MODERN);
    }

    /**
     * Ghasts 12, 30 and 60 blocks away in the direction of the planet we orbit, photographed with each sky mode
     * (far_things_modern, far_things_legacy): a planet drawn by the sky must not hide what is in front of it. (Ghasts,
     * not blocks: the player floats above the deep-space dimension's build height, where only ships have blocks.)
     */
    private static void farThingShots() {
        TOUR.add(mc -> {
            var universe = ClientUniverse.getUniverse();
            var position = ClientUniverse.getReceivedPosition();
            var date = ClientUniverse.getRenderDate(0);
            var frame = position.getFrame();
            var planet = universe.getPlanets().stream().filter(p -> p.frame().getName().equalsIgnoreCase(frame.getName()))
                    .findFirst().orElseThrow();
            var d = planet.posInMyFrame(date, position.getPosition(date), frame).negate().normalize();
            var side = d.crossProduct(org.hipparchus.geometry.euclidean.threed.Vector3D.PLUS_J).normalize();
            var camera = mc.gameRenderer.getMainCamera().getPosition();
            command(mc, "difficulty normal"); // a peaceful world removes ghasts at once
            int[][] spots = {{12, -5}, {30, 0}, {60, 12}};
            for (int[] spot : spots) {
                double x = camera.x + d.getX() * spot[0] + side.getX() * spot[1];
                double y = camera.y + d.getY() * spot[0] + side.getY() * spot[1] - 2;
                double z = camera.z + d.getZ() * spot[0] + side.getZ() * spot[1];
                command(mc, String.format(java.util.Locale.ROOT, "summon minecraft:ghast %.1f %.1f %.1f {NoAI:1b,NoGravity:1b,Silent:1b}", x, y, z));
            }
            mc.options.hideGui = true;
            mc.player.setYRot((float) Math.toDegrees(Math.atan2(-d.getX(), d.getZ())));
            mc.player.setXRot((float) Math.toDegrees(Math.asin(-d.getY())));
            LOG.info("SMOKE far things toward {} from {}, direction {}", planet.frame().getName(), camera, d);
            return 60;
        });
        TOUR.add(mc -> {
            shot(mc, "far_things_modern");
            return 5;
        });
        skyMode(RocketConfig.SkyRenderingSystem.LEGACY);
        TOUR.add(mc -> {
            shot(mc, "far_things_legacy");
            return 5;
        });
        skyMode(RocketConfig.SkyRenderingSystem.MODERN);
    }

    /**
     * The instance box's forcefield from 4 blocks inside its +X wall, with a ghast 6 blocks beyond the wall
     * (forcefield_modern, forcefield_legacy): both modes draw it after entities, so it lies over the ghast.
     */
    private static void forcefieldShots() {
        TOUR.add(mc -> {
            var camera = mc.gameRenderer.getMainCamera().getPosition();
            var box = dev.devce.rocketnautics.content.orbit.DeepSpaceData.getBoxForPosition(camera).bounds();
            command(mc, String.format(java.util.Locale.ROOT, "tp @s %.1f %.2f %.1f 270 0", box.maxX - 4, camera.y - 1.62, camera.z));
            command(mc, String.format(java.util.Locale.ROOT, "summon minecraft:ghast %.1f %.1f %.1f {NoAI:1b,NoGravity:1b,Silent:1b}",
                    box.maxX + 6, camera.y - 2, camera.z));
            LOG.info("SMOKE forcefield: box {}, camera {}", box, camera);
            return 60;
        });
        TOUR.add(mc -> {
            mc.options.hideGui = true;
            mc.player.setYRot(270);
            mc.player.setXRot(0);
            return 20;
        });
        TOUR.add(mc -> {
            shot(mc, "forcefield_modern");
            return 5;
        });
        skyMode(RocketConfig.SkyRenderingSystem.LEGACY);
        TOUR.add(mc -> {
            shot(mc, "forcefield_legacy");
            return 5;
        });
        skyMode(RocketConfig.SkyRenderingSystem.MODERN);
    }

    /** The direction a body is drawn in from deep space, as UniverseRenderer draws it (-posInMyFrame). */
    private static org.hipparchus.geometry.euclidean.threed.Vector3D drawnFromOrbit(dev.devce.rocketnautics.content.orbit.universe.CubePlanet body) {
        var position = ClientUniverse.getReceivedPosition();
        var date = ClientUniverse.getRenderDate(0);
        return body.posInMyFrame(date, position.getPosition(date), position.getFrame()).negate();
    }

    private static dev.devce.rocketnautics.content.orbit.universe.CubePlanet body(String name) {
        return ClientUniverse.getUniverse().getPlanets().stream().filter(p -> p.frame().getName().equalsIgnoreCase(name))
                .findFirst().orElseThrow();
    }

    /** Turns the player to look along d (world axes) plus {pitch, yaw} degrees. */
    private static void look(Minecraft mc, org.joml.Vector3f d, float[] offset) {
        d = new org.joml.Vector3f(d).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) Math.toDegrees(Math.asin(-d.y));
        mc.player.setYRot(yaw + offset[1]);
        mc.player.setXRot(net.minecraft.util.Mth.clamp(pitch + offset[0], -90, 90));
    }

    private static org.joml.Vector3f f(org.hipparchus.geometry.euclidean.threed.Vector3D v) {
        return new org.joml.Vector3f((float) v.getX(), (float) v.getY(), (float) v.getZ());
    }

    /**
     * Reads back the Modern sky's RGBA16F buffer (sky_hdr, sky notes item 10) and logs how many pixels went past 1.0:
     * the ones the 8-bit target clipped, each channel on its own, before 379.
     */
    private static void hdrCheck(String what) {
        TOUR.add(mc -> {
            var sky = dev.devce.rocketnautics.client.render.spaceRenderer.SkyTarget.hdrBuffer();
            check(sky != null, "the Modern sky draws into its RGBA16F buffer (" + what + ")");
            if (sky == null) return 0;
            int n = sky.width() * sky.height();
            java.nio.FloatBuffer buf = org.lwjgl.system.MemoryUtil.memAllocFloat(n * 4);
            try {
                com.mojang.blaze3d.platform.GlStateManager._bindTexture(sky.colorTexture());
                org.lwjgl.opengl.GL11.glGetTexImage(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, 0, org.lwjgl.opengl.GL11.GL_RGBA,
                        org.lwjgl.opengl.GL11.GL_FLOAT, buf);
                com.mojang.blaze3d.platform.GlStateManager._bindTexture(0);
                int over = 0;
                float max = 0;
                for (int i = 0; i < n; i++) {
                    float m = Math.max(buf.get(i * 4), Math.max(buf.get(i * 4 + 1), buf.get(i * 4 + 2)));
                    if (m > 1.0f) over++;
                    max = Math.max(max, m);
                }
                LOG.info("SMOKE hdr {}: {} of {} sky pixels above 1.0 (max {}), which the 8-bit target clipped before 379",
                        what, over, n, String.format("%.2f", max));
            } finally {
                org.lwjgl.system.MemoryUtil.memFree(buf);
            }
            return 0;
        });
    }

    /**
     * The overworld from 20,000 km with modernPlanetTextures WORLD (its own planet_texture, a biome map of this world) and
     * BAKED (the built-in earth set): planets_world, planets_baked (sky notes item 5).
     */
    private static void planetTextureShots() {
        // 20,000 km out on the overworld's day side: the sun behind us, the whole planet lit.
        orbitAt("overworld", 20000000, mc -> {
            var sun = ClientUniverse.getUniverse().getPlanets().stream().filter(p -> p.extras().star()).findFirst().orElseThrow();
            var toSun = sun.getPosition(ClientUniverse.getRenderDate(0), body("overworld").orekitFrame());
            return toSun.getX() >= 0 ? 0 : 180;
        });
        TOUR.add(mc -> dev.devce.rocketnautics.client.DeepSpaceHandler.serverTexture(body("overworld").id()) != null ? 20 : -1);
        TOUR.add(mc -> {
            var texture = dev.devce.rocketnautics.client.DeepSpaceHandler.serverTexture(body("overworld").id());
            check(texture != null && !texture.getId().getPath().startsWith("textures/planet"),
                    "the overworld's own texture (a biome map of this world) reached the Modern sky: " + (texture == null ? null : texture.getId()));
            mc.options.hideGui = true;
            look(mc, f(drawnFromOrbit(body("overworld"))), new float[]{0, 0});
            return 40;
        });
        TOUR.add(mc -> {
            shot(mc, "planets_world");
            RocketConfig.CLIENT.modernPlanetTextures.set(RocketConfig.ModernPlanetTextures.BAKED);
            return 40;
        });
        TOUR.add(mc -> {
            shot(mc, "planets_baked");
            RocketConfig.CLIENT.modernPlanetTextures.set(RocketConfig.ModernPlanetTextures.WORLD);
            return 20;
        });
    }

    /** The angle, in degrees, of our position around the body we orbit, in the orbit's (XY) plane. */
    private static double orbitAngle() {
        var position = ClientUniverse.getReceivedPosition();
        var p = position.getPosition(ClientUniverse.getRenderDate(0));
        return Math.toDegrees(Math.atan2(p.getY(), p.getX()));
    }

    /**
     * Puts us in a circular orbit {@code altitude} metres above {@code body}, at {@code angle} degrees around it now
     * (the orbit command's phase is the angle at the universe's epoch, so the first insertion measures how far the
     * orbit has turned since). Orbits lie in the XY plane, so angle 0 puts the body due -X of us, on the horizon.
     */
    private static void orbitAt(String body, double altitude, java.util.function.ToDoubleFunction<Minecraft> angle) {
        commands(String.format(java.util.Locale.ROOT, "cosmo orbit %s %.0f 0 0", body, altitude));
        TOUR.add(mc -> ClientUniverse.hasReceivedPosition()
                && body.equalsIgnoreCase(ClientUniverse.getReceivedPosition().getFrame().getName()) ? 60 : -1);
        double[] target = new double[1];
        TOUR.add(mc -> {
            target[0] = angle.applyAsDouble(mc);
            double turned = orbitAngle();
            long phase = Math.floorMod(Math.round(target[0] - turned), 360L);
            LOG.info("SMOKE orbit {}: the orbit turned {} deg since the epoch; inserting at phase {} for {} deg now",
                    body, String.format("%.1f", turned), phase, String.format("%.1f", target[0]));
            command(mc, String.format(java.util.Locale.ROOT, "cosmo orbit %s %.0f 0 %d", body, altitude, phase));
            return 20;
        });
        TOUR.add(mc -> ClientUniverse.hasReceivedPosition()
                && Math.abs(Math.IEEEremainder(orbitAngle() - target[0], 360)) < 2 ? 60 : -1);
    }

    /**
     * Culling (sky notes item 9). From 9,950 km above the gas giant (22,550 km from its centre) the camera looks 78
     * degrees to one side of it: its limb is still on screen. The rule before 379 (centre more than about 77 degrees
     * off with FOV 70, and farther than about 22,400 km) skipped it there; the view-cone test keeps it. cull_centre,
     * cull_limb.
     */
    private static void cullShots() {
        orbitAt("gas_giant", 9950000, mc -> 0);
        float[][] aims = {{0, 0}, {0, 78}};
        String[] names = {"cull_centre", "cull_limb"};
        for (int i = 0; i < aims.length; i++) {
            float[] aim = aims[i];
            String name = names[i];
            TOUR.add(mc -> {
                mc.options.hideGui = true;
                look(mc, f(drawnFromOrbit(body("gas_giant"))), aim);
                return 40;
            });
            TOUR.add(mc -> {
                var drawn = drawnFromOrbit(body("gas_giant"));
                var dir = f(drawn).normalize();
                var forward = mc.gameRenderer.getMainCamera().getLookVector();
                double off = Math.toDegrees(Math.acos(net.minecraft.util.Mth.clamp(forward.dot(dir), -1f, 1f)));
                float fov = mc.options.fov().get() / 180.0f;
                float alignment = Math.clamp((forward.dot(dir) + 1.0f) * 0.5f, 0.0f, 1.0f);
                boolean oldRuleSkips = alignment < 1 - fov && drawn.getNormSq() > 5 * 10e13f;
                LOG.info("SMOKE cull {}: gas giant {} km away, centre {} deg off the view axis; the rule before 379 {}",
                        name, Math.round(drawn.getNorm() / 1000), String.format("%.1f", off), oldRuleSkips ? "skipped it" : "drew it");
                if (name.equals("cull_limb")) check(oldRuleSkips, "the old culling rule would have skipped the gas giant whose limb is on screen");
                shot(mc, name);
                return 5;
            });
        }
    }

    /**
     * The Modern sky from the moon's surface (sky notes item 1): Earth, the sun and the star field, and the same view
     * with Legacy (which draws nothing there). Checks that the sun is drawn at the height the moon's clock gives it.
     * moon_earth, moon_sun, moon_up, moon_horizon, moon_earth_legacy, moon_high (1,100 m: with Cosmonautics'
     * high-altitude view).
     */
    private static void moonShots() {
        // 100,000 ticks (5,000 s) on, about 62 degrees further round the moon's 8-hour month than the new world's
        // eclipse line-up: the sun stands clear of Earth.
        TOUR.add(mc -> {
            var server = mc.getSingleplayerServer();
            server.execute(() -> {
                try {
                    var data = dev.devce.rocketnautics.content.orbit.DeepSpaceData.getInstance(server);
                    var ticks = dev.devce.rocketnautics.content.orbit.DeepSpaceData.class.getDeclaredField("universeTicks");
                    ticks.setAccessible(true);
                    ticks.setLong(data, ticks.getLong(data) + 100000);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            });
            return 60;
        });
        commands("gamemode creative", "execute in rocketnautics:moon run tp @s 0 140 0");
        arriveIn(dev.devce.rocketnautics.content.RocketDimensions.MOON);
        TOUR.add(mc -> {
            mc.player.getAbilities().flying = true;
            return 100;
        });
        TOUR.add(mc -> {
            var cam = mc.gameRenderer.getMainCamera().getPosition();
            var sky = dev.devce.rocketnautics.client.render.spaceRenderer.SpaceRenderer.surfaceSky(mc.level, cam, 0);
            check(sky != null, "the Modern sky draws on the moon's surface");
            if (sky == null) return 0;
            var sun = ClientUniverse.getUniverse().getPlanets().stream().filter(p -> p.extras().star()).findFirst().orElseThrow();
            var toSun = sky.skyRotation().transform(f(sun.posInMyFrame(sky.date(), sky.position().getPosition(), sky.planet().orekitFrame()).negate())).normalize();
            double drawnElevation = Math.toDegrees(Math.asin(toSun.y));
            long t = Math.floorMod(mc.level.getDayTime(), 24000L);
            long fromNoon = Math.min(Math.abs(t - 6000), 24000 - Math.abs(t - 6000));
            double clockElevation = 90.0 - fromNoon * 180.0 / 12000.0;
            LOG.info("SMOKE moon: day time {}, sun drawn {} deg above the horizon, the clock puts it at {} deg",
                    t, String.format("%.2f", drawnElevation), String.format("%.2f", clockElevation));
            check(Math.abs(drawnElevation - clockElevation) < 2.0,
                    "the moon sky's sun matches the moon's clock (" + String.format("%.1f", drawnElevation) + " vs " + String.format("%.1f", clockElevation) + " deg)");
            return 0;
        });
        surfaceShot("moon_earth", "overworld");
        surfaceShot("moon_sun", null);
        shots("moon_up", new float[]{-90, 0});
        TOUR.add(mc -> {
            // Toward the sun, but level: the ground, the horizon and the black sky over it.
            mc.player.setXRot(10);
            return 40;
        });
        TOUR.add(mc -> {
            shot(mc, "moon_horizon");
            return 5;
        });
        skyMode(RocketConfig.SkyRenderingSystem.LEGACY);
        surfaceShot("moon_earth_legacy", "overworld");
        skyMode(RocketConfig.SkyRenderingSystem.MODERN);
        commands("tp @s 0 1100 0");
        TOUR.add(mc -> {
            mc.player.getAbilities().flying = true;
            return 100;
        });
        surfaceShot("moon_high", "overworld");
    }

    /** Looks from a planet's surface at a body (by frame name; null: the star) as the Modern sky draws it, then a shot. */
    private static void surfaceShot(String file, @org.jetbrains.annotations.Nullable String bodyName) {
        TOUR.add(mc -> {
            mc.options.hideGui = true;
            var cam = mc.gameRenderer.getMainCamera().getPosition();
            var sky = dev.devce.rocketnautics.client.render.spaceRenderer.SpaceRenderer.surfaceSky(mc.level, cam, 0);
            if (sky == null) {
                // Legacy: the same aim, worked out as Modern would.
                RocketConfig.CLIENT.skyRenderingSystem.set(RocketConfig.SkyRenderingSystem.MODERN);
                sky = dev.devce.rocketnautics.client.render.spaceRenderer.SpaceRenderer.surfaceSky(mc.level, cam, 0);
                RocketConfig.CLIENT.skyRenderingSystem.set(RocketConfig.SkyRenderingSystem.LEGACY);
            }
            var target = bodyName == null
                    ? ClientUniverse.getUniverse().getPlanets().stream().filter(p -> p.extras().star()).findFirst().orElseThrow()
                    : body(bodyName);
            var dir = sky.skyRotation().transform(f(target.posInMyFrame(sky.date(), sky.position().getPosition(), sky.planet().orekitFrame()).negate()));
            look(mc, dir, new float[]{0, 0});
            LOG.info("SMOKE {}: {} at {} deg above the horizon", file, target.frame().getName(),
                    String.format("%.1f", Math.toDegrees(Math.asin(new org.joml.Vector3f(dir).normalize().y))));
            return 60;
        });
        TOUR.add(mc -> {
            shot(mc, file);
            return 5;
        });
    }

    /** The size of one of PlanetRenderer's per-planet maps. */
    private static int planetResources(String field) {
        try {
            var f = dev.devce.rocketnautics.client.render.spaceRenderer.PlanetRenderer.class.getDeclaredField(field);
            f.setAccessible(true);
            return ((java.util.Map<?, ?>) f.get(null)).size();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void aimAtSun(String file, float[] offset) {
        TOUR.add(mc -> {
            mc.options.hideGui = true;
            var universe = ClientUniverse.getUniverse();
            var position = ClientUniverse.getReceivedPosition();
            var date = ClientUniverse.getRenderDate(0);
            var frame = position.getFrame();
            var sun = universe.getPlanets().stream().filter(p -> p.extras().star()).findFirst().orElseThrow();
            var drawn = sun.posInMyFrame(date, position.getPosition(date), frame).negate();
            var camera = mc.gameRenderer.getMainCamera().getPosition();
            var flare = sun.getPosition(date, frame).subtract(new org.hipparchus.geometry.euclidean.threed.Vector3D(camera.x, camera.y, camera.z));
            double apart = Math.toDegrees(org.hipparchus.geometry.euclidean.threed.Vector3D.angle(drawn, flare));
            var d = drawn.normalize();
            float yaw = (float) Math.toDegrees(Math.atan2(-d.getX(), d.getZ()));
            float pitch = (float) Math.toDegrees(Math.asin(-d.getY()));
            LOG.info("SMOKE flare {}: frame {}, sun at {} km, drawn at yaw {} pitch {}, flare light {} deg away",
                    file, frame.getName(), Math.round(drawn.getNorm() / 1000), yaw, pitch, String.format("%.3f", apart));
            mc.player.setYRot(yaw + offset[1]);
            mc.player.setXRot(net.minecraft.util.Mth.clamp(pitch + offset[0], -90, 90));
            return 40;
        });
        TOUR.add(mc -> {
            var cam = mc.gameRenderer.getMainCamera();
            LOG.info("SMOKE flare {}: camera yaw {} pitch {} (player {} {}), at {}", file, cam.getYRot(), cam.getXRot(),
                    mc.player.getYRot(), mc.player.getXRot(), cam.getPosition());
            shot(mc, file);
            return 5;
        });
    }

    private static void skyMode(RocketConfig.SkyRenderingSystem mode) {
        TOUR.add(mc -> {
            RocketConfig.CLIENT.skyRenderingSystem.set(mode);
            return 40;
        });
    }

    private static void buildTour() {
        TOUR.clear();
        tourIndex = 0;
        deadline = 2400;
        float[] up = {-90, 0};
        float[] high = {-45, 0};
        float[] ahead = {-15, 180};
        boolean atmospherics = net.neoforged.fml.ModList.get().isLoaded("aeronauticswinds");
        // The Modern lens flare (sky notes, item 3): the sun straight ahead, off-centre, off-screen and behind, first in
        // an orbit around the overworld, then in one around the sun itself. Logs how far the flare's light position is
        // from the sun as drawn.
        flareShots("flare_earth");
        farThingShots();
        forcefieldShots();
        commands("cosmo orbit sol 2000000000");
        TOUR.add(mc -> {
            var position = ClientUniverse.getReceivedPosition();
            return ClientUniverse.hasReceivedPosition()
                    && "sol".equalsIgnoreCase(position.getFrame().getName()) ? 100 : -1;
        });
        flareShots("flare_sol");
        // A new universe from the server (the same one again here) frees the Modern sky's per-planet GPU resources
        // (baked textures, optical-depth tables) and the client's position; the next position packet brings the sky
        // back, and drawing makes them again. Leaving a world and a resource reload use the same release.
        TOUR.add(mc -> {
            int textures = planetResources("planetTextures");
            int tables = planetResources("planetAtmosphereOpticalDepthMaps");
            check(textures > 0, "the Modern sky made planet textures (" + textures + ") and optical-depth tables (" + tables + ")");
            ClientUniverse.receiveUniverse(ClientUniverse.getUniverse());
            textures = planetResources("planetTextures");
            tables = planetResources("planetAtmosphereOpticalDepthMaps");
            check(textures == 0 && tables == 0 && !ClientUniverse.hasReceivedPosition(),
                    "a new universe freed them (" + textures + " textures, " + tables + " tables left) and the old position");
            return 0;
        });
        TOUR.add(mc -> ClientUniverse.hasReceivedPosition() ? 60 : -1);
        TOUR.add(mc -> {
            int textures = planetResources("planetTextures");
            check(textures > 0, "the Modern sky made them again for the new universe (" + textures + " textures)");
            return 0;
        });
        shots("after_new_universe", new float[]{0, 90});
        planetTextureShots();
        if (atmospherics) {
            // In deep space, the only place the Modern renderer draws. In the pack Atmospherics has no air there (its
            // dimension_air files), so it never starts events there by itself; here they are forced.
            commands("atmospherics event start meteor_shower", "atmospherics event start gigantic_jet", "tick sprint 1300");
            sprintDone();
            shots("atmos_space_modern", up, ahead);
            skyMode(RocketConfig.SkyRenderingSystem.LEGACY);
            shots("atmos_space_legacy", up, ahead);
            skyMode(RocketConfig.SkyRenderingSystem.MODERN);
        } else {
            TOUR.add(mc -> {
                check(true, "Create: Atmospherics not installed: its sky events skipped");
                return 0;
            });
        }
        cullShots();
        moonShots();
        // A planet: the overworld at night, at ground level and at 1,600 m (Cosmonautics' high-altitude sky).
        commands("execute in minecraft:overworld run tp @s 0 100 -3000", "gamemode creative", "gamerule doDaylightCycle false",
                "weather clear", "time set midnight");
        arriveIn(net.minecraft.world.level.Level.OVERWORLD);
        TOUR.add(mc -> {
            mc.player.getAbilities().flying = true;
            var post = foundry.veil.api.client.render.VeilRenderSystem.renderer().getPostProcessingManager();
            var active = post.getActivePipelines().stream().map(e -> e.getPipeline().toString()).toList();
            LOG.info("SMOKE Veil post pipelines active in the overworld: {}", active);
            check(active.stream().noneMatch(id -> id.startsWith("rocketnautics:") && post.getPipeline(
                            net.minecraft.resources.ResourceLocation.parse(id)) == null),
                    "no missing Cosmonautics post pipeline left active in Veil (active: " + active + ")");
            return 0;
        });
        if (atmospherics) {
            commands("atmospherics event start meteor_shower", "atmospherics event start geomagnetic_storm", "tick sprint 1300");
            sprintDone();
            shots("atmos_night_ground", up, high, ahead);
            commands("tp @s 0 1600 -3000");
            TOUR.add(mc -> {
                mc.player.getAbilities().flying = true;
                return 100;
            });
            shots("atmos_night_high", up, high, ahead);
            // The eclipse's moon crosses the sun around the middle of the event (4,200 to 5,400 ticks long): sprint it
            // about 2,400 ticks in, starting the shorter halo and arc on the way.
            commands("tp @s 0 100 -3000", "time set noon", "atmospherics event start solar_eclipse", "tick sprint 1650");
            sprintDone();
            commands("atmospherics event start sun_halo", "atmospherics event start circumzenithal_arc", "tick sprint 750");
            sprintDone();
            shots("atmos_day_ground", up, high);
        }
        // The End keeps its own sky: Cosmonautics must not turn it into the overworld's.
        commands("execute in minecraft:the_end run tp @s 0 100 0");
        arriveIn(net.minecraft.world.level.Level.END);
        TOUR.add(mc -> {
            mc.player.getAbilities().flying = true;
            var skyType = mc.level.effects().skyType();
            check(skyType == net.minecraft.client.renderer.DimensionSpecialEffects.SkyType.END,
                    "the End's sky type is END (" + skyType + ")");
            boolean mixed = java.util.Arrays.stream(net.minecraft.client.renderer.DimensionSpecialEffects.class.getDeclaredMethods())
                    .anyMatch(m -> m.getName().contains("rocketnautics"));
            check(!mixed, "no Cosmonautics mixin in DimensionSpecialEffects");
            return 0;
        });
        shots("end_sky", high, ahead);
    }

    /** The canvas menu's entry whose text starts with prefix, as a right-click opens it. */
    private static com.lowdragmc.lowdraglib2.gui.util.TreeNode<net.minecraft.util.Tuple<com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture,
            net.minecraft.network.chat.Component>, Runnable> menuLeaf(ProbeGraphView view, String prefix) {
        for (var node : view.menuAt(300, 200).build().getChildren()) {
            var name = com.lowdragmc.lowdraglib2.gui.util.TreeBuilder.Menu.getName(node.getKey());
            if (name != null && name.getString().startsWith(prefix) && node.getContent() != null) return node;
        }
        return null;
    }

    /** Pitch and yaw of the sky screenshots: down, ahead, up and to the side. */
    private static final float[][] SKY_LOOKS = {{90, 0}, {0, 0}, {-60, 90}};

    private static final String CARTRIDGE = "smoke_cart";
    private static final String MAIN_LUA = "function init()\n  x = 1\nend\n\nfunction update()\n  clear(0x0C1018)\nend\n";

    @SuppressWarnings("unchecked")
    private static <T> T studioField(MFDCartridgeEditorScreen studio, String name) throws ReflectiveOperationException {
        return (T) field(studio, name);
    }

    private static Object field(Object owner, String name) throws ReflectiveOperationException {
        var f = owner.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(owner);
    }

    private static String lastConsoleLine(MFDCartridgeEditorScreen studio) throws ReflectiveOperationException {
        var console = (com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView) field(studio, "console");
        var lines = console.getContentHost().getChildren();
        if (lines.isEmpty()) return "";
        var last = lines.getLast();
        return last instanceof com.lowdragmc.lowdraglib2.gui.ui.elements.Label label && label.getValue() != null
                ? label.getValue().getString() : String.valueOf(last);
    }

    private static GraphEditorView editor(Minecraft mc) throws ReflectiveOperationException {
        var field = ProbeEditorScreen.class.getDeclaredField("editor");
        field.setAccessible(true);
        return (GraphEditorView) field.get(mc.screen);
    }

    private static NodeModel addNode(GraphModel model, Class<? extends Node> nodeClass, float x, float y) {
        var data = new GraphNodeCreationData(model, new Vector2f(x, y), SpawnFlags.DEFAULT, null);
        return (NodeModel) CustomGraphModelImpl.createNodeFromData(data, nodeClass);
    }

    private static NodeModel find(GraphModel model, Class<? extends Node> nodeClass) {
        for (var node : model.getNodeModels()) {
            if (node instanceof NodeModel nm && node instanceof ICustomNodeModel custom && nodeClass.isInstance(custom.getNode())) {
                return nm;
            }
        }
        return null;
    }

    private static void check(boolean ok, String what) {
        (ok ? notes : failures).add(what);
        LOG.info("SMOKE {} {}", ok ? "ok  " : "FAIL", what);
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), msg -> LOG.info("SMOKE screenshot {}", name));
    }

    private static void finish(Minecraft mc) {
        done = true;
        String result = (failures.isEmpty() ? "PASS" : "FAIL") + "\n" + String.join("\n", failures)
                + "\n--\n" + String.join("\n", notes) + "\n";
        LOG.info("SMOKE RESULT {}", result);
        try {
            Files.writeString(mc.gameDirectory.toPath().resolve("smoke-result.txt"), result);
        } catch (Exception e) {
            LOG.error("SMOKE could not write its result", e);
        }
        mc.stop();
    }
}
