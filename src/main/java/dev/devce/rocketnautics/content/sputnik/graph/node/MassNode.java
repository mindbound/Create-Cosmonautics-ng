package dev.devce.rocketnautics.content.sputnik.graph.node;

import com.lowdragmc.kilagraph.graph.core.OutputPort;
import com.lowdragmc.kilagraph.graph.exec.EvalContext;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.NodeAttribute;
import dev.devce.rocketnautics.content.blocks.SputnikBlockEntity;
import dev.devce.rocketnautics.content.sputnik.graph.ProbeGraph;

/** The mass of the ship the probe is on, and whether it is on one. */
@NodeAttribute(name = "sputnik_mass", group = "sputnik_probe/sputnik_sensors", graphTypes = ProbeGraph.class)
public class MassNode extends ProbeSensorNode {

    @OutputPort(display = "Mass") public double mass;
    @OutputPort(name = "on_ship", display = "On ship") public boolean onShip;

    @Override
    protected void read(SputnikBlockEntity probe, EvalContext ctx) {
        ctx.setOutput("mass", probe.getShipMass());
        ctx.setOutput("on_ship", probe.getSubLevel() != null);
    }

    @Override
    protected void readDefaults(EvalContext ctx) {
        ctx.setOutput("mass", 0d);
        ctx.setOutput("on_ship", false);
    }
}
