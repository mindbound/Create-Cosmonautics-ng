package dev.devce.rocketnautics.content.sputnik.graph.node;

import com.lowdragmc.kilagraph.graph.core.OutputPort;
import com.lowdragmc.kilagraph.graph.exec.EvalContext;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.NodeAttribute;
import dev.devce.rocketnautics.content.blocks.SputnikBlockEntity;
import dev.devce.rocketnautics.content.sputnik.graph.ProbeGraph;

@NodeAttribute(name = "sputnik_altitude", group = "sputnik_probe/sputnik_sensors", graphTypes = ProbeGraph.class)
public class AltitudeNode extends ProbeSensorNode {

    @OutputPort(display = "Altitude") public double altitude;

    @Override
    protected void read(SputnikBlockEntity probe, EvalContext ctx) {
        ctx.setOutput("altitude", probe.getAltitude());
    }

    @Override
    protected void readDefaults(EvalContext ctx) {
        ctx.setOutput("altitude", 0d);
    }
}
