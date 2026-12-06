package dev.devce.rocketnautics.content.sputnik.graph.node;

import com.lowdragmc.kilagraph.graph.core.OutputPort;
import com.lowdragmc.kilagraph.graph.exec.EvalContext;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.NodeAttribute;
import dev.devce.rocketnautics.content.blocks.SputnikBlockEntity;
import dev.devce.rocketnautics.content.sputnik.graph.ProbeGraph;
import org.joml.Vector3f;

/**
 * Which way the probe points: pitch, yaw and roll in degrees (yaw 0-360 from +Z towards +X), and the unit vector it
 * faces. On the ground, or on no ship, it faces +Z level.
 */
@NodeAttribute(name = "sputnik_attitude", group = "sputnik_probe/sputnik_sensors", graphTypes = ProbeGraph.class)
public class AttitudeNode extends ProbeSensorNode {

    @OutputPort(display = "Pitch") public double pitch;
    @OutputPort(display = "Yaw") public double yaw;
    @OutputPort(display = "Roll") public double roll;
    @OutputPort(display = "Forward") public Vector3f forward;

    @Override
    protected void read(SputnikBlockEntity probe, EvalContext ctx) {
        var f = probe.getForwardVector();
        ctx.setOutput("pitch", probe.getAttitudePitch());
        ctx.setOutput("yaw", probe.getAttitudeYaw());
        ctx.setOutput("roll", probe.getAttitudeRoll());
        ctx.setOutput("forward", new Vector3f((float) f.x, (float) f.y, (float) f.z));
    }

    @Override
    protected void readDefaults(EvalContext ctx) {
        ctx.setOutput("pitch", 0d);
        ctx.setOutput("yaw", 0d);
        ctx.setOutput("roll", 0d);
        ctx.setOutput("forward", new Vector3f(0, 0, 1));
    }
}
