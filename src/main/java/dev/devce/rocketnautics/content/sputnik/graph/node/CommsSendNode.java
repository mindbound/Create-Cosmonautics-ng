package dev.devce.rocketnautics.content.sputnik.graph.node;

import com.lowdragmc.kilagraph.graph.core.AnnotatedNode;
import com.lowdragmc.kilagraph.graph.core.InputPort;
import com.lowdragmc.kilagraph.graph.exec.EvalContext;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.NodeAttribute;
import dev.devce.rocketnautics.content.blocks.SputnikBlockEntity;
import dev.devce.rocketnautics.content.sputnik.comms.SputnikCommsManager;
import dev.devce.rocketnautics.content.sputnik.graph.ProbeGraph;
import dev.devce.rocketnautics.content.sputnik.graph.ProbeValues;

import java.util.Map;
import java.util.function.Function;

/**
 * Broadcasts a number to every other probe on a channel, every tick while Enabled. Channel 0 sends nothing. The
 * latest sender on a channel wins; a probe never hears itself. Half of the ImGui editor's Satellite Comms.
 */
@NodeAttribute(name = "sputnik_comms_send", group = "sputnik_probe/sputnik_wireless", graphTypes = ProbeGraph.class)
public class CommsSendNode extends AnnotatedNode implements ProbeOutputNode {

    @InputPort(display = "Channel") public int channel = 0;
    @InputPort(display = "Value") public double value = 0;
    @InputPort(display = "Enabled") public boolean enabled = true;

    @Override
    public void evaluate(EvalContext ctx) {
    }

    @Override
    public void output(SputnikBlockEntity probe, Function<String, Object> inputs, Map<String, String> shownInEditor) {
        Integer channel = EvalContext.coerce(inputs.apply("channel"), Integer.class);
        if (channel == null || channel <= 0 || probe.getLevel() == null) return;
        if (!(inputs.apply("enabled") instanceof Boolean enabled) || !enabled) return;
        SputnikCommsManager.send(probe.getSputnikId(), channel, ProbeValues.number(inputs.apply("value"), 0),
                probe.getLevel().getGameTime());
    }

    @Override
    public boolean isThreadSafe() {
        return false;
    }
}
