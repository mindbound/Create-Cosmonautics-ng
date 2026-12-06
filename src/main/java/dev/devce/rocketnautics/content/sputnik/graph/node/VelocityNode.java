package dev.devce.rocketnautics.content.sputnik.graph.node;

import com.lowdragmc.kilagraph.graph.core.OutputPort;
import com.lowdragmc.kilagraph.graph.exec.EvalContext;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.NodeAttribute;
import dev.devce.rocketnautics.content.blocks.SputnikBlockEntity;
import dev.devce.rocketnautics.content.sputnik.graph.ProbeGraph;

@NodeAttribute(name = "sputnik_velocity", group = "sputnik_probe/sputnik_sensors", graphTypes = ProbeGraph.class)
public class VelocityNode extends ProbeSensorNode {

    @OutputPort(display = "Speed") public double speed;

    @Override
    protected void read(SputnikBlockEntity probe, EvalContext ctx) {
        ctx.setOutput("speed", probe.getVelocity());
    }

    @Override
    protected void readDefaults(EvalContext ctx) {
        ctx.setOutput("speed", 0d);
    }
}
