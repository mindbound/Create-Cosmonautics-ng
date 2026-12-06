package dev.devce.rocketnautics.content.sputnik.graph.node;

import com.lowdragmc.kilagraph.graph.core.InputPort;
import com.lowdragmc.kilagraph.graph.core.OutputPort;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.NodeAttribute;
import dev.devce.rocketnautics.api.peripherals.IPeripheral;
import dev.devce.rocketnautics.content.sputnik.graph.ProbeGraph;

import java.util.function.Function;

/** Lights or shuts down an engine. */
@NodeAttribute(name = "sputnik_ignition", group = "sputnik_probe/sputnik_actuators", graphTypes = ProbeGraph.class)
public class IgnitionNode extends ProbeActuatorNode {

    @InputPort(display = "Engine ID") public int id = -1;
    @InputPort(display = "Ignite") public boolean ignite = false;
    @OutputPort(display = "Running") public boolean running;

    @Override
    protected void write(IPeripheral engine, Function<String, Object> inputs) {
        engine.writeValue("ignition", bool(inputs, "ignite", false) ? 1.0 : 0.0);
    }

    @Override
    protected void readBack(IPeripheral engine, Output out) {
        out.set("running", engine.readValue("active") > 0.5);
    }

    @Override
    protected void readDefaults(Output out) {
        out.set("running", false);
    }
}
