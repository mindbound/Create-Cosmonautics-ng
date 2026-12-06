package dev.devce.rocketnautics.content.sputnik.graph.node;

import com.lowdragmc.kilagraph.graph.core.AnnotatedNode;
import com.lowdragmc.kilagraph.graph.core.InputPort;
import com.lowdragmc.kilagraph.graph.core.OutputPort;
import com.lowdragmc.kilagraph.graph.exec.EvalContext;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.NodeAttribute;
import dev.devce.rocketnautics.content.blocks.SputnikBlockEntity;
import dev.devce.rocketnautics.content.blocks.sputnik_link.SputnikLinkManager;
import dev.devce.rocketnautics.content.sputnik.graph.ProbeEnvironment;
import dev.devce.rocketnautics.content.sputnik.graph.ProbeGraph;
import dev.devce.rocketnautics.content.sputnik.graph.ProbeValues;

import java.util.Map;
import java.util.function.Function;

/**
 * Talks to a Sputnik Link block by its ID: sends a signal (0-15) that a link in receiver mode emits as redstone, and
 * reads the redstone a link in transmitter mode picks up. Link ID 0 does nothing. As the ImGui editor's Sputnik Link.
 */
@NodeAttribute(name = "sputnik_link", group = "sputnik_probe/sputnik_wireless", graphTypes = ProbeGraph.class)
public class SputnikLinkNode extends AnnotatedNode implements ProbeOutputNode {

    @InputPort(display = "Link ID") public int link = 0;
    @InputPort(display = "Send") public int send = 0;
    @OutputPort(display = "Received") public int received;
    @OutputPort(display = "Active") public boolean active;

    @Override
    public void evaluate(EvalContext ctx) {
        int link = ctx.getInt("link", 0);
        int received = link > 0 && ProbeEnvironment.probeOf(ctx) != null ? SputnikLinkManager.getReceivedSignal(link) : 0;
        ctx.setOutput("received", received);
        ctx.setOutput("active", received > 0);
    }

    @Override
    public void output(SputnikBlockEntity probe, Function<String, Object> inputs, Map<String, String> shownInEditor) {
        Integer link = EvalContext.coerce(inputs.apply("link"), Integer.class);
        if (link == null || link <= 0 || probe.getLevel() == null) return;
        SputnikLinkManager.setTransmittedSignal(probe.getSputnikId(), link, ProbeValues.signal(inputs.apply("send")),
                probe.getLevel().getGameTime());
        int received = SputnikLinkManager.getReceivedSignal(link);
        shownInEditor.put("received", ProbeValues.format(received));
        shownInEditor.put("active", ProbeValues.format(received > 0));
    }

    @Override
    public boolean isThreadSafe() {
        return false;
    }
}
