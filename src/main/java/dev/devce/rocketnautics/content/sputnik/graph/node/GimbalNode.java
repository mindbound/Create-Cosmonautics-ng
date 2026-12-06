package dev.devce.rocketnautics.content.sputnik.graph.node;

import com.lowdragmc.kilagraph.graph.core.InputPort;
import com.lowdragmc.kilagraph.graph.core.OutputPort;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.NodeAttribute;
import dev.devce.rocketnautics.api.peripherals.IPeripheral;
import dev.devce.rocketnautics.content.sputnik.graph.ProbeGraph;

import java.util.function.Function;

/** Points an engine's nozzle: pitch and yaw, each -1 to 1 of its range. The ImGui editor's Vector Control. */
@NodeAttribute(name = "sputnik_gimbal", group = "sputnik_probe/sputnik_actuators", graphTypes = ProbeGraph.class)
public class GimbalNode extends ProbeActuatorNode {

    @InputPort(display = "Engine ID") public int id = -1;
    @InputPort(display = "Pitch") public double pitch = 0;
    @InputPort(display = "Yaw") public double yaw = 0;
    @OutputPort(name = "current_pitch", display = "Pitch now") public double currentPitch;
    @OutputPort(name = "current_yaw", display = "Yaw now") public double currentYaw;

    @Override
    protected void write(IPeripheral engine, Function<String, Object> inputs) {
        engine.writeValues("gimbal",
                Math.clamp(number(inputs, "pitch", 0), -1.0, 1.0),
                Math.clamp(number(inputs, "yaw", 0), -1.0, 1.0));
    }

    @Override
    protected void readBack(IPeripheral engine, Output out) {
        out.set("current_pitch", engine.readValue("pitch"));
        out.set("current_yaw", engine.readValue("yaw"));
    }

    @Override
    protected void readDefaults(Output out) {
        out.set("current_pitch", 0d);
        out.set("current_yaw", 0d);
    }
}
