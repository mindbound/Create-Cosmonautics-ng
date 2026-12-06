package dev.devce.rocketnautics.gametest;

import com.lowdragmc.kilagraph.blueprint.BlueprintGraph;
import com.lowdragmc.kilagraph.blueprint.nodes.math.AddNode;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.graph.Graph;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.Node;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.NodeAttribute;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.itemlibrary.GraphNodeCreationData;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.SpawnFlags;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.graph.CustomGraphModelImpl;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.NodeModel;
import dev.devce.rocketnautics.RocketNautics;
import dev.devce.rocketnautics.content.blocks.SputnikBlockEntity;
import dev.devce.rocketnautics.content.sputnik.graph.ProbeGraph;
import dev.devce.rocketnautics.content.sputnik.graph.node.AltitudeNode;
import dev.devce.rocketnautics.content.sputnik.graph.node.DisplayNode;
import dev.devce.rocketnautics.content.sputnik.graph.node.MassNode;
import dev.devce.rocketnautics.content.sputnik.storage.SputnikStorageManager;
import dev.devce.rocketnautics.registry.RocketBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Vector2f;

/**
 * The Sputnik probe graph (LDLib2 editor + KilaGraph runtime): which nodes a probe offers, that a graph keeps
 * node names and constants through a save, and that it runs on a probe. Run with {@code ./gradlew runGameTestServer}.
 */
@GameTestHolder(RocketNautics.MODID)
@PrefixGameTestTemplate(false)
public final class ProbeGraphGameTests {

    private static final BlockPos PROBE = BlockPos.ZERO;

    private ProbeGraphGameTests() {}

    @GameTest(template = "empty")
    public static void probeOffersComputationNodesOnly(GameTestHelper helper) {
        var nodes = ProbeGraph.probeNodes();
        helper.assertTrue(nodes.contains(AltitudeNode.class), "a probe should offer its Altitude node");
        helper.assertTrue(nodes.contains(AddNode.class), "a probe should offer KilaGraph's Add node");
        for (var cls : nodes) {
            var attribute = cls.getAnnotation(NodeAttribute.class);
            helper.assertTrue(attribute != null, cls.getName() + " has no @NodeAttribute");
            String group = attribute.group();
            helper.assertFalse(group.startsWith("mc") || group.startsWith("ui"),
                    "a probe should not offer " + attribute.name() + " (group " + group + ")");
            helper.assertFalse(attribute.name().equals("exec_print"), "a probe should not offer Print");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void probeRefusesWorldNodes(GameTestHelper helper) {
        Class<? extends Node> worldNode = null;
        for (var cls : BlueprintGraph.NODE_REGISTRY.getNodeClasses()) {
            if (cls.getAnnotation(NodeAttribute.class).group().startsWith("mc/action")) {
                worldNode = cls;
                break;
            }
        }
        helper.assertTrue(worldNode != null, "KilaGraph should have mc/action nodes");
        var graph = new ProbeGraph();
        addNode(graph, AltitudeNode.class);
        helper.assertTrue(graph.usesOnlyProbeNodes(), "a graph of probe nodes should be accepted");
        addNode(graph, worldNode);
        helper.assertFalse(graph.usesOnlyProbeNodes(), "a graph with " + worldNode.getSimpleName() + " should be refused");
        helper.succeed();
    }

    /** The old editor's reported bugs: node names and constants lost on save. Then the saved graph runs. */
    @GameTest(template = "empty")
    public static void probeGraphKeepsNamesAndConstantsAndRuns(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        var graph = altitudePlusOne("alt+1");
        var loaded = ProbeGraph.load(registries, graph.save(registries));

        NodeModel display = find(loaded, DisplayNode.class);
        helper.assertTrue(display != null, "the display node should survive a save");
        helper.assertValueEqual(display.getTitle().getString(), "Altitude plus one", "renamed node title");

        helper.setBlock(PROBE, RocketBlocks.SPUTNIK.get());
        var probe = (SputnikBlockEntity) helper.getBlockEntity(PROBE);
        probe.setProbeGraph(loaded);
        helper.succeedWhen(() -> assertShowsAltitudePlusOne(helper, probe, "alt+1"));
    }

    /** A probe with a saved graph loads and runs it by itself, as after a world reload or chunk load. */
    @GameTest(template = "empty")
    public static void probeLoadsItsSavedGraph(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var registries = helper.getLevel().registryAccess();
        int id = SputnikStorageManager.allocateId(server);
        SputnikStorageManager.saveProbeGraph(server, id, altitudePlusOne("saved").save(registries));

        helper.setBlock(PROBE, RocketBlocks.SPUTNIK.get());
        var probe = (SputnikBlockEntity) helper.getBlockEntity(PROBE);
        probe.setSputnikId(id);
        helper.succeedWhen(() -> {
            helper.assertTrue(probe.getProbeRuntime() != null, "the probe should load its saved graph");
            assertShowsAltitudePlusOne(helper, probe, "saved");
        });
    }

    /** Mass and On ship off a ship: a probe on the ground is on no ship. Also checks live values reach the editor. */
    @GameTest(template = "empty")
    public static void probeReportsLiveValues(GameTestHelper helper) {
        var graph = new ProbeGraph();
        var mass = addNode(graph, MassNode.class);
        helper.setBlock(PROBE, RocketBlocks.SPUTNIK.get());
        var probe = (SputnikBlockEntity) helper.getBlockEntity(PROBE);
        probe.setProbeGraph(graph);
        helper.succeedWhen(() -> {
            var live = probe.getProbeRuntime().captureLiveValues();
            var values = live.getCompound(mass.getUid().toString());
            helper.assertValueEqual(values.getString("on_ship"), "false", "On ship, for a probe on the ground");
            helper.assertTrue(values.contains("mass"), "live values should include Mass");
        });
    }

    private static ProbeGraph altitudePlusOne(String label) {
        var graph = new ProbeGraph();
        var altitude = addNode(graph, AltitudeNode.class);
        var add = addNode(graph, AddNode.class);
        var display = addNode(graph, DisplayNode.class);
        add.getInputConstantsById().get("in2").setValue(1f);
        setOption(display, "label", label);
        display.setName("Altitude plus one");
        graph.graphModel.createWire(add.getInputsById().get("in1"), altitude.getOutputsById().get("altitude"));
        graph.graphModel.createWire(display.getInputsById().get("value"), add.getOutputsById().get("out"));
        return graph;
    }

    private static void assertShowsAltitudePlusOne(GameTestHelper helper, SputnikBlockEntity probe, String label) {
        String shown = probe.getDisplayBridge().get(label);
        helper.assertTrue(shown != null, "the display should write under its label '" + label + "'");
        double expected = probe.getAltitude() + 1;
        double actual = Double.parseDouble(shown);
        helper.assertTrue(Math.abs(actual - expected) < 0.01,
                "display shows " + shown + ", expected altitude + 1 = " + expected);
    }

    private static NodeModel addNode(Graph graph, Class<? extends Node> nodeClass) {
        var data = new GraphNodeCreationData(graph.graphModel, new Vector2f(), SpawnFlags.DEFAULT, null);
        return (NodeModel) CustomGraphModelImpl.createNodeFromData(data, nodeClass);
    }

    private static void setOption(NodeModel node, String optionId, Object value) {
        for (var option : node.getNodeOptions()) {
            if (option.id.equals(optionId)) {
                node.getInputConstantsById().get(option.portModel.getUniqueName()).setValue(value);
                node.defineNode();
                return;
            }
        }
        throw new IllegalArgumentException("no option " + optionId);
    }

    private static NodeModel find(ProbeGraph graph, Class<? extends Node> nodeClass) {
        for (var model : graph.graphModel.getNodeModels()) {
            if (model instanceof NodeModel node && model instanceof com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.ICustomNodeModel custom
                    && nodeClass.isInstance(custom.getNode())) {
                return node;
            }
        }
        return null;
    }
}
