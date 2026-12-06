package dev.devce.rocketnautics.content.sputnik.graph.node;

import com.lowdragmc.kilagraph.graph.core.InputPort;
import com.lowdragmc.kilagraph.graph.core.OutputPort;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.NodeAttribute;
import dev.devce.rocketnautics.api.peripherals.IPeripheral;
import dev.devce.rocketnautics.content.sputnik.graph.ProbeGraph;

import java.util.function.Function;

/** Sets an engine's throttle, 0 to 1. */
@NodeAttribute(name = "sputnik_thrust", group = "sputnik_probe/sputnik_actuators", graphTypes = ProbeGraph.class)
public class ThrustNode extends ProbeActuatorNode {

    @InputPort(display = "Engine ID") public int id = -1;
    @InputPort(display = "Throttle") public double throttle = 0;
    @OutputPort(display = "Thrust") public double thrust;

    @Override
    protected void write(IPeripheral engine, Function<String, Object> inputs) {
        engine.writeValue("throttle", Math.clamp(number(inputs, "throttle", 0), 0.0, 1.0));
    }

    @Override
    protected void readBack(IPeripheral engine, Output out) {
        out.set("thrust", engine.readValue("thrust"));
    }

    @Override
    protected void readDefaults(Output out) {
        out.set("thrust", 0d);
    }
}
