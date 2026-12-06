package dev.devce.rocketnautics.content.sputnik.graph.node;

import com.lowdragmc.kilagraph.graph.core.InputPort;
import com.lowdragmc.kilagraph.graph.core.OutputPort;
import com.lowdragmc.kilagraph.graph.exec.EvalContext;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.NodeAttribute;
import dev.devce.rocketnautics.content.blocks.SputnikBlockEntity;
import dev.devce.rocketnautics.content.sputnik.comms.SputnikCommsManager;
import dev.devce.rocketnautics.content.sputnik.graph.ProbeGraph;

/**
 * What another probe last sent on a channel within the last two ticks: its value and the sender's probe ID. Active is
 * off (and the value 0) when nobody is sending. Half of the ImGui editor's Satellite Comms.
 */
@NodeAttribute(name = "sputnik_comms_receive", group = "sputnik_probe/sputnik_wireless", graphTypes = ProbeGraph.class)
public class CommsReceiveNode extends ProbeSensorNode {

    @InputPort(display = "Channel") public int channel = 0;
    @OutputPort(display = "Value") public double value;
    @OutputPort(display = "From probe") public int from;
    @OutputPort(display = "Active") public boolean active;

    @Override
    protected void read(SputnikBlockEntity probe, EvalContext ctx) {
        int channel = ctx.getInt("channel", 0);
        long now = probe.getLevel() == null ? 0 : probe.getLevel().getGameTime();
        var packet = channel > 0 ? SputnikCommsManager.receive(probe.getSputnikId(), channel, now) : null;
        if (packet == null) {
            readDefaults(ctx);
            return;
        }
        ctx.setOutput("value", packet.data);
        ctx.setOutput("from", packet.senderSputnikId);
        ctx.setOutput("active", true);
    }

    @Override
    protected void readDefaults(EvalContext ctx) {
        ctx.setOutput("value", 0d);
        ctx.setOutput("from", 0);
        ctx.setOutput("active", false);
    }
}
