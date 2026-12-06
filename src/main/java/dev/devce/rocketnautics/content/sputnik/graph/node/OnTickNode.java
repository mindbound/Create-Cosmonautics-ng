package dev.devce.rocketnautics.content.sputnik.graph.node;

import com.lowdragmc.kilagraph.graph.core.AnnotatedNode;
import com.lowdragmc.kilagraph.graph.core.ExecOutputPort;
import com.lowdragmc.kilagraph.graph.exec.ExecContext;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.NodeAttribute;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.type.TypeHandles.ExecutionFlow;
import dev.devce.rocketnautics.content.sputnik.graph.ProbeGraph;

/**
 * Starts a flow every game tick the probe runs: for logic with state (Set Variable, Do Once, Gate, Flip Flop).
 * A graph made only of values and outputs needs none.
 */
@NodeAttribute(name = "sputnik_on_tick", group = "sputnik_probe", graphTypes = ProbeGraph.class)
public class OnTickNode extends AnnotatedNode {

    @ExecOutputPort public ExecutionFlow next;

    @Override
    public void execute(ExecContext ctx) {
        ctx.flow("next");
    }
}
