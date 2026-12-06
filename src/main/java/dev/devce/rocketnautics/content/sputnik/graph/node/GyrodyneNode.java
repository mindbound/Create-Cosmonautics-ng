package dev.devce.rocketnautics.content.sputnik.graph.node;

import com.lowdragmc.kilagraph.graph.core.InputPort;
import com.lowdragmc.kilagraph.graph.core.OutputPort;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.NodeAttribute;
import dev.devce.rocketnautics.api.peripherals.IPeripheral;
import dev.devce.rocketnautics.content.blocks.gyrodyne.GyrodyneMode;
import dev.devce.rocketnautics.content.sputnik.graph.ProbeGraph;

import java.util.function.Function;

/**
 * Runs a gyrodyne. Mode is its index (0 Off, 1 SAS, 2 Hold, 3 Prograde, 4 Retrograde, 5 Normal, 6 Antinormal,
 * 7 Radial in, 8 Radial out, 9 Horizon, 10 Sun); -1 leaves the mode alone. Enabled off switches it off; on, with
 * the mode left alone, turns an idle gyrodyne to SAS. As in the ImGui editor's Gyrodyne Control.
 */
@NodeAttribute(name = "sputnik_gyrodyne", group = "sputnik_probe/sputnik_actuators", graphTypes = ProbeGraph.class)
public class GyrodyneNode extends ProbeActuatorNode {

    @InputPort(display = "Gyrodyne ID") public int id = -1;
    @InputPort(display = "Mode") public int mode = -1;
    @InputPort(display = "Enabled") public boolean enabled = true;
    @OutputPort(name = "current_mode", display = "Mode now") public int currentMode;
    @OutputPort(name = "mode_name", display = "Mode name") public String modeName;
    @OutputPort(display = "Active") public boolean active;
    @OutputPort(name = "rotor_speed", display = "Rotor speed") public double rotorSpeed;
    @OutputPort(name = "tilt_x", display = "Tilt X") public double tiltX;
    @OutputPort(name = "tilt_z", display = "Tilt Z") public double tiltZ;

    @Override
    protected void write(IPeripheral gyro, Function<String, Object> inputs) {
        int mode = (int) Math.round(number(inputs, "mode", -1));
        boolean setMode = mode >= 0 && mode < GyrodyneMode.values().length;
        if (setMode) gyro.writeValue("mode", mode);
        if (!bool(inputs, "enabled", true)) {
            gyro.writeValue("off", 1.0);
        } else if (!setMode && gyro.readValue("mode") == 0.0) {
            gyro.writeValue("sas", 1.0);
        }
    }

    @Override
    protected void readBack(IPeripheral gyro, Output out) {
        int mode = (int) Math.round(gyro.readValue("mode"));
        out.set("current_mode", mode);
        out.set("mode_name", GyrodyneMode.fromIndex(mode).name());
        out.set("active", gyro.readValue("active") > 0.5);
        out.set("rotor_speed", gyro.readValue("rotorspeed"));
        out.set("tilt_x", gyro.readValue("tilt_x"));
        out.set("tilt_z", gyro.readValue("tilt_z"));
    }

    @Override
    protected void readDefaults(Output out) {
        out.set("current_mode", 0);
        out.set("mode_name", GyrodyneMode.OFF.name());
        out.set("active", false);
        out.set("rotor_speed", 0d);
        out.set("tilt_x", 0d);
        out.set("tilt_z", 0d);
    }
}
