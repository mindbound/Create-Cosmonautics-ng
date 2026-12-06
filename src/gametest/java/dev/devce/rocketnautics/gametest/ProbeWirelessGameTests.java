package dev.devce.rocketnautics.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.Create;
import com.simibubi.create.content.redstone.link.IRedstoneLinkable;
import com.simibubi.create.content.redstone.link.RedstoneLinkNetworkHandler.Frequency;
import com.simibubi.create.infrastructure.config.AllConfigs;
import dev.devce.rocketnautics.content.blocks.LinkedSignalHandler;
import net.createmod.catnip.data.Couple;
import com.simibubi.create.content.redstone.link.LinkBehaviour;
import com.simibubi.create.content.redstone.link.RedstoneLinkBlockEntity;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import dev.devce.rocketnautics.RocketNautics;
import dev.devce.rocketnautics.content.blocks.SputnikBlockEntity;
import dev.devce.rocketnautics.content.blocks.sputnik_link.SputnikLinkManager;
import dev.devce.rocketnautics.content.sputnik.graph.ProbeGraph;
import dev.devce.rocketnautics.content.sputnik.graph.node.CommsReceiveNode;
import dev.devce.rocketnautics.content.sputnik.graph.node.CommsSendNode;
import dev.devce.rocketnautics.content.sputnik.graph.node.DisplayNode;
import dev.devce.rocketnautics.content.sputnik.graph.node.RedstoneLinkReceiveNode;
import dev.devce.rocketnautics.content.sputnik.graph.node.RedstoneLinkSendNode;
import dev.devce.rocketnautics.content.sputnik.graph.node.SputnikLinkNode;
import dev.devce.rocketnautics.content.sputnik.storage.SputnikStorageManager;
import dev.devce.rocketnautics.registry.RocketBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.devce.rocketnautics.gametest.ProbeGraphGameTests.addNode;
import static dev.devce.rocketnautics.gametest.ProbeGraphGameTests.find;
import static dev.devce.rocketnautics.gametest.ProbeGraphGameTests.setOption;

/**
 * The probe graph's wireless nodes: Sputnik Link, probe-to-probe comms, and Create Redstone Links on two-item
 * frequencies. Channels and link IDs are high so these tests don't meet other tests' or a world's.
 */
@GameTestHolder(RocketNautics.MODID)
@PrefixGameTestTemplate(false)
public final class ProbeWirelessGameTests {

    private static final BlockPos PROBE = BlockPos.ZERO;
    private static final BlockPos OTHER_PROBE = new BlockPos(2, 0, 0);

    private ProbeWirelessGameTests() {}

    /** Send reaches the link (clamped to 15); Received is what a link in transmitter mode picks up. */
    @GameTest(template = "empty")
    public static void probeTalksToASputnikLink(GameTestHelper helper) {
        int linkId = 900_001;
        SputnikLinkManager.setReceivedSignal(linkId, 7);

        var graph = new ProbeGraph();
        var link = addNode(graph, SputnikLinkNode.class);
        link.getInputConstantsById().get("link").setValue(linkId);
        link.getInputConstantsById().get("send").setValue(20);
        var display = addNode(graph, DisplayNode.class);
        setOption(display, "label", "link");
        graph.graphModel.createWire(display.getInputsById().get("value"), link.getOutputsById().get("received"));

        var probe = probe(helper, PROBE, graph);
        helper.succeedWhen(() -> {
            assertEqual(helper, SputnikLinkManager.getTransmittedSignal(linkId), 15, "signal sent to the link, clamped");
            assertEqual(helper, probe.getDisplayBridge().get("link"), "7", "Display wired to Received");
            var live = probe.getProbeRuntime().captureLiveValues().getCompound(link.getUid().toString());
            assertEqual(helper, live.getString("active"), "true", "Sputnik Link's live Active");
        });
    }

    /** One probe sends on a channel, another hears it with the sender's ID; the sender doesn't hear itself. */
    @GameTest(template = "empty")
    public static void probesTalkOverComms(GameTestHelper helper) {
        int channel = 900_002;
        var senderGraph = new ProbeGraph();
        var send = addNode(senderGraph, CommsSendNode.class);
        send.getInputConstantsById().get("channel").setValue(channel);
        send.getInputConstantsById().get("value").setValue(42.5);
        var echo = addNode(senderGraph, CommsReceiveNode.class);
        echo.getInputConstantsById().get("channel").setValue(channel);

        var listenerGraph = new ProbeGraph();
        var receive = addNode(listenerGraph, CommsReceiveNode.class);
        receive.getInputConstantsById().get("channel").setValue(channel);
        var display = addNode(listenerGraph, DisplayNode.class);
        setOption(display, "label", "comms");
        listenerGraph.graphModel.createWire(display.getInputsById().get("value"), receive.getOutputsById().get("value"));

        var sender = probe(helper, PROBE, senderGraph);
        var listener = probe(helper, OTHER_PROBE, listenerGraph);
        helper.succeedWhen(() -> {
            assertEqual(helper, listener.getDisplayBridge().get("comms"), "42.500", "the value the other probe sent");
            var heard = listener.getProbeRuntime().captureLiveValues().getCompound(receive.getUid().toString());
            assertEqual(helper, heard.getString("from"), Integer.toString(sender.getSputnikId()), "From probe");
            var own = sender.getProbeRuntime().captureLiveValues().getCompound(echo.getUid().toString());
            assertEqual(helper, own.getString("active"), "false", "a probe hearing its own channel");
        });
    }

    /**
     * A probe hears a real Create Redstone Link that was already on before the probe started listening, and another
     * probe's transmitter. The frequency items go through a save first. A wrong frequency hears nothing.
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void probesUseCreateRedstoneLinks(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        var listenerGraph = new ProbeGraph();
        var fromCreate = addNode(listenerGraph, RedstoneLinkReceiveNode.class);
        fromCreate.getInputConstantsById().get("first").setValue(Items.DIAMOND);
        fromCreate.getInputConstantsById().get("second").setValue(Items.GOLD_INGOT);
        var fromProbe = addNode(listenerGraph, RedstoneLinkReceiveNode.class);
        fromProbe.getInputConstantsById().get("first").setValue(Items.EMERALD);
        var wrong = addNode(listenerGraph, RedstoneLinkReceiveNode.class);
        wrong.getInputConstantsById().get("first").setValue(Items.DIAMOND);
        var display = addNode(listenerGraph, DisplayNode.class);
        setOption(display, "label", "create");
        listenerGraph.graphModel.createWire(display.getInputsById().get("value"), fromCreate.getOutputsById().get("strength"));
        var loaded = ProbeGraph.load(registries, listenerGraph.save(registries));
        var loadedFromCreate = find(loaded, RedstoneLinkReceiveNode.class);
        helper.assertTrue(loadedFromCreate != null, "Redstone Link Receive should survive a save");

        var senderGraph = new ProbeGraph();
        var send = addNode(senderGraph, RedstoneLinkSendNode.class);
        send.getInputConstantsById().get("first").setValue(Items.EMERALD);
        send.getInputConstantsById().get("strength").setValue(12);

        // A link needs a block to sit on: one that drops as an item crashes the test server (no deep space there).
        BlockPos createLink = new BlockPos(4, 1, 0);
        helper.setBlock(createLink.below(), Blocks.STONE);
        helper.setBlock(createLink, AllBlocks.REDSTONE_LINK.getDefaultState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, net.minecraft.core.Direction.UP));
        helper.startSequence()
                .thenExecuteAfter(2, () -> {
                    var link = BlockEntityBehaviour.get((SmartBlockEntity) helper.getBlockEntity(createLink), LinkBehaviour.TYPE);
                    link.setFrequency(true, new ItemStack(Items.DIAMOND));
                    link.setFrequency(false, new ItemStack(Items.GOLD_INGOT));
                })
                .thenExecuteAfter(2, () -> helper.setBlock(createLink.east(), Blocks.REDSTONE_BLOCK))
                .thenWaitUntil(() -> assertEqual(helper,
                        ((RedstoneLinkBlockEntity) helper.getBlockEntity(createLink)).getSignal(), 15, "the Create link transmitting"))
                .thenExecuteAfter(5, () -> {
                    probe(helper, OTHER_PROBE, senderGraph);
                    probe(helper, PROBE, loaded);
                })
                .thenWaitUntil(() -> {
                    var listener = (SputnikBlockEntity) helper.getBlockEntity(PROBE);
                    var live = listener.getProbeRuntime().captureLiveValues();
                    assertEqual(helper, listener.getDisplayBridge().get("create"), "15", "the Create link's signal");
                    assertEqual(helper, live.getCompound(uid(loaded, fromProbe)).getString("strength"), "12",
                            "the other probe's signal");
                    assertEqual(helper, live.getCompound(uid(loaded, wrong)).getString("powered"), "false",
                            "a frequency nobody sends on");
                })
                .thenSucceed();
    }

    /**
     * Create tells a receiver that isn't a link block its strength only when a transmitter changes. A probe's receiver
     * still hears a transmitter that was already steady when it started listening, and stops hearing one that moved
     * out of range (as on a ship) without changing its signal.
     */
    @GameTest(template = "empty")
    public static void probeReceiversDontKeepStaleSignals(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos at = helper.absolutePos(PROBE);
        var first = new ItemStack(Items.LAPIS_LAZULI);
        var second = new ItemStack(Items.REDSTONE);
        var steady = new SteadyLink(Couple.create(Frequency.of(first), Frequency.of(second)), at.east(3), 15);
        Create.REDSTONE_LINK_NETWORK_HANDLER.addToNetwork(level, steady);
        try {
            assertEqual(helper, LinkedSignalHandler.getSignal(level, first, second, at), 15.0,
                    "a receiver added next to a steady transmitter");
            steady.location = at.east(AllConfigs.server().logistics.linkRange.get() + 10);
            assertEqual(helper, LinkedSignalHandler.getSignal(level, first, second, at), 0.0,
                    "after the transmitter moved out of range");
        } finally {
            Create.REDSTONE_LINK_NETWORK_HANDLER.removeFromNetwork(level, steady);
        }
        helper.succeed();
    }

    /** A transmitter that never tells the network it changed, like a Create link with a steady input. */
    private static final class SteadyLink implements IRedstoneLinkable {
        private final Couple<Frequency> key;
        private final int strength;
        BlockPos location;

        SteadyLink(Couple<Frequency> key, BlockPos location, int strength) {
            this.key = key;
            this.location = location;
            this.strength = strength;
        }

        @Override public int getTransmittedStrength() { return strength; }
        @Override public void setReceivedStrength(int power) {}
        @Override public boolean isListening() { return false; }
        @Override public boolean isAlive() { return true; }
        @Override public Couple<Frequency> getNetworkKey() { return key; }
        @Override public BlockPos getLocation() { return location; }
    }

    /** As GameTestHelper.assertValueEqual, which crashes the server when the actual value is null (not there yet). */
    private static void assertEqual(GameTestHelper helper, Object actual, Object expected, String what) {
        helper.assertTrue(java.util.Objects.equals(actual, expected), what + ": expected " + expected + ", was " + actual);
    }

    private static SputnikBlockEntity probe(GameTestHelper helper, BlockPos pos, ProbeGraph graph) {
        helper.setBlock(pos, RocketBlocks.SPUTNIK.get());
        var probe = (SputnikBlockEntity) helper.getBlockEntity(pos);
        probe.setSputnikId(SputnikStorageManager.allocateId(helper.getLevel().getServer()));
        probe.setProbeGraph(graph);
        return probe;
    }

    /** A node's id in a graph loaded from a save: the same as in the graph that was saved. */
    private static String uid(ProbeGraph loaded, com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.NodeModel saved) {
        for (var model : loaded.graphModel.getNodeModels()) {
            if (model.getUid().equals(saved.getUid())) return model.getUid().toString();
        }
        throw new AssertionError("node " + saved.getUid() + " was not saved");
    }
}
