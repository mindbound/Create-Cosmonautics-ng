package dev.devce.rocketnautics.content.sputnik.graph;

import com.lowdragmc.kilagraph.graph.core.AnnotatedNode;
import com.lowdragmc.kilagraph.graph.exec.GraphExecutor;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.port.PortDirection;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.type.TypeHandles;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.ICustomNodeModel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.NodeModel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.PortModel;
import com.mojang.logging.LogUtils;
import dev.devce.rocketnautics.content.blocks.SputnikBlockEntity;
import dev.devce.rocketnautics.content.sputnik.graph.node.OnTickNode;
import dev.devce.rocketnautics.content.sputnik.graph.node.ProbeActuatorNode;
import dev.devce.rocketnautics.content.sputnik.graph.node.ProbeOutputNode;
import net.minecraft.nbt.CompoundTag;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Runs a probe's graph on the server, once per game tick: first every On Tick flow, then every output node
 * (display, ...), which pulls its inputs. Values are worked out fresh each tick.
 *
 * <p>A node that throws stops only its own flow or output. The first failure is logged with its stack trace;
 * later ones are not, until the graph is replaced. The editor shows the last error.</p>
 */
public final class ProbeGraphRuntime {

    private static final Logger LOGGER = LogUtils.getLogger();

    /** Snapshot key for the last error, beside the node uids. */
    public static final String ERROR_KEY = "_error";

    private final SputnikBlockEntity probe;
    private final ProbeGraph graph;
    private final GraphExecutor executor;

    /** Values the output nodes showed this tick, by node uid, then port id. */
    private final Map<String, Map<String, String>> shownByOutputs = new HashMap<>();
    private boolean failureLogged;
    private String lastError;

    public ProbeGraphRuntime(SputnikBlockEntity probe, ProbeGraph graph) {
        this.probe = probe;
        this.graph = graph;
        this.executor = new GraphExecutor(graph, new ProbeEnvironment(probe));
        // The graph only changes when a new one replaces this runtime.
        this.executor.setGraphFrozen(true);
    }

    public ProbeGraph graph() {
        return graph;
    }

    public void tick() {
        executor.clearCache();
        shownByOutputs.clear();
        lastError = null;

        List<NodeModel> outputs = new ArrayList<>();
        for (var model : graph.graphModel.getNodeModels()) {
            if (!(model instanceof NodeModel node) || !(model instanceof ICustomNodeModel custom)) continue;
            if (custom.getNode() instanceof OnTickNode) {
                try {
                    executor.executeFrom(node);
                } catch (RuntimeException e) {
                    fail(node, e);
                }
            } else if (custom.getNode() instanceof ProbeOutputNode) {
                outputs.add(node);
            }
        }
        // Engines and gyrodynes first, so a Display wired to what they report shows this tick's values.
        outputs.sort(Comparator.comparingInt(node -> ((ICustomNodeModel) node).getNode() instanceof ProbeActuatorNode ? 0 : 1));

        for (var node : outputs) {
            var output = (ProbeOutputNode) ((ICustomNodeModel) node).getNode();
            var inputs = node.getInputsById();
            var shown = new HashMap<String, String>();
            try {
                output.output(probe, id -> executor.pullInputValue(inputs.get(id)), shown);
            } catch (RuntimeException e) {
                fail(node, e);
            }
            if (!shown.isEmpty()) shownByOutputs.put(node.getUid().toString(), shown);
        }
    }

    private void fail(NodeModel node, RuntimeException e) {
        lastError = node.getTitle().getString() + ": " + e.getMessage();
        if (!failureLogged) {
            failureLogged = true;
            LOGGER.error("Sputnik probe sp{} at {}: graph node '{}' failed; further failures of this graph are not logged",
                    probe.getSputnikId(), probe.getBlockPos(), node.getTitle().getString(), e);
        }
    }

    /**
     * What the editor shows next to ports: every output of a node that only computes, plus what output nodes
     * showed this tick. Keyed by node uid, then port id; values are text. Runs between ticks, so it reads this
     * tick's values where they were worked out, and works out the rest (nodes nothing reads).
     */
    public CompoundTag captureLiveValues() {
        var tag = new CompoundTag();
        for (var model : graph.graphModel.getNodeModels()) {
            if (!(model instanceof NodeModel node) || !(model instanceof ICustomNodeModel custom)) continue;
            if (!(custom.getNode() instanceof AnnotatedNode) || custom.getNode() instanceof ProbeOutputNode) continue;
            if (hasExecPorts(node)) continue;
            var nodeTag = new CompoundTag();
            for (PortModel port : node.getOutputsById().values()) {
                if (port.getDirection() != PortDirection.OUTPUT) continue;
                try {
                    nodeTag.putString(port.getPortId(), ProbeValues.format(executor.evaluate(port, null)));
                } catch (RuntimeException e) {
                    nodeTag.putString(port.getPortId(), "error");
                }
            }
            if (!nodeTag.isEmpty()) tag.put(node.getUid().toString(), nodeTag);
        }
        shownByOutputs.forEach((uid, shown) -> {
            var nodeTag = new CompoundTag();
            shown.forEach(nodeTag::putString);
            tag.put(uid, nodeTag);
        });
        if (lastError != null) tag.putString(ERROR_KEY, lastError);
        return tag;
    }

    private static boolean hasExecPorts(NodeModel node) {
        for (var port : node.getInputsById().values()) {
            if (port.getDataTypeHandle() == TypeHandles.EXECUTION_FLOW) return true;
        }
        for (var port : node.getOutputsById().values()) {
            if (port.getDataTypeHandle() == TypeHandles.EXECUTION_FLOW) return true;
        }
        return false;
    }
}
