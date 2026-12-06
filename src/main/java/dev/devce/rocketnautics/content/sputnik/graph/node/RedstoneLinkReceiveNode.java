package dev.devce.rocketnautics.content.sputnik.graph.node;

import com.lowdragmc.kilagraph.graph.core.AnnotatedNode;
import com.lowdragmc.kilagraph.graph.core.InputPort;
import com.lowdragmc.kilagraph.graph.core.OutputPort;
import com.lowdragmc.kilagraph.graph.exec.EvalContext;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.NodeAttribute;
import dev.devce.rocketnautics.content.blocks.LinkedSignalHandler;
import dev.devce.rocketnautics.content.blocks.SputnikBlockEntity;
import dev.devce.rocketnautics.content.sputnik.graph.ProbeEnvironment;
import dev.devce.rocketnautics.content.sputnik.graph.ProbeGraph;
import dev.devce.rocketnautics.content.sputnik.graph.ProbeValues;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Map;
import java.util.function.Function;

/**
 * A Create Redstone Link receiver at the probe: the strongest signal on the frequency of two items within Create's
 * range of the probe. It listens every tick, wired or not, so the link stays in Create's network.
 */
@NodeAttribute(name = "sputnik_redstone_link_receive", group = "sputnik_probe/sputnik_wireless", graphTypes = ProbeGraph.class)
public class RedstoneLinkReceiveNode extends AnnotatedNode implements ProbeOutputNode {

    @InputPort(display = "Frequency 1") public Item first = Items.AIR;
    @InputPort(display = "Frequency 2") public Item second = Items.AIR;
    @OutputPort(display = "Strength") public int strength;
    @OutputPort(display = "Powered") public boolean powered;

    @Override
    public void evaluate(EvalContext ctx) {
        SputnikBlockEntity probe = ProbeEnvironment.probeOf(ctx);
        int strength = probe == null || probe.getLevel() == null ? 0 : (int) LinkedSignalHandler.getSignal(probe.getLevel(),
                stack(ctx.getInputRaw("first")), stack(ctx.getInputRaw("second")), probe.getBlockPos());
        ctx.setOutput("strength", strength);
        ctx.setOutput("powered", strength > 0);
    }

    @Override
    public void output(SputnikBlockEntity probe, Function<String, Object> inputs, Map<String, String> shownInEditor) {
        if (probe.getLevel() == null) return;
        int strength = (int) LinkedSignalHandler.getSignal(probe.getLevel(), stack(inputs.apply("first")),
                stack(inputs.apply("second")), probe.getBlockPos());
        shownInEditor.put("strength", ProbeValues.format(strength));
        shownInEditor.put("powered", ProbeValues.format(strength > 0));
    }

    /** A frequency slot's stack: one of the item, or empty. */
    static ItemStack stack(Object item) {
        return item instanceof Item i && i != Items.AIR ? new ItemStack(i) : ItemStack.EMPTY;
    }

    @Override
    public boolean isThreadSafe() {
        return false;
    }
}
