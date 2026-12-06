package dev.devce.rocketnautics.content.sputnik.graph.node;

import com.lowdragmc.kilagraph.graph.core.AnnotatedNode;
import com.lowdragmc.kilagraph.graph.core.InputPort;
import com.lowdragmc.kilagraph.graph.exec.EvalContext;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.NodeAttribute;
import dev.devce.rocketnautics.content.blocks.LinkedSignalHandler;
import dev.devce.rocketnautics.content.blocks.SputnikBlockEntity;
import dev.devce.rocketnautics.content.sputnik.graph.ProbeGraph;
import dev.devce.rocketnautics.content.sputnik.graph.ProbeValues;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.Map;
import java.util.function.Function;

/**
 * A Create Redstone Link transmitter at the probe: sends a strength (0-15) on the frequency of two items, like a
 * Redstone Link's two slots. Create's range applies from the probe's position (on a ship, where the ship is).
 */
@NodeAttribute(name = "sputnik_redstone_link_send", group = "sputnik_probe/sputnik_wireless", graphTypes = ProbeGraph.class)
public class RedstoneLinkSendNode extends AnnotatedNode implements ProbeOutputNode {

    @InputPort(display = "Frequency 1") public Item first = Items.AIR;
    @InputPort(display = "Frequency 2") public Item second = Items.AIR;
    @InputPort(display = "Strength") public int strength = 0;

    @Override
    public void evaluate(EvalContext ctx) {
    }

    @Override
    public void output(SputnikBlockEntity probe, Function<String, Object> inputs, Map<String, String> shownInEditor) {
        if (probe.getLevel() == null) return;
        LinkedSignalHandler.setSignal(probe.getLevel(), RedstoneLinkReceiveNode.stack(inputs.apply("first")),
                RedstoneLinkReceiveNode.stack(inputs.apply("second")), probe.getBlockPos(), ProbeValues.signal(inputs.apply("strength")));
    }

    @Override
    public boolean isThreadSafe() {
        return false;
    }
}
