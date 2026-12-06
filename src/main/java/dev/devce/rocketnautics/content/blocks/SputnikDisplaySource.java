package dev.devce.rocketnautics.content.blocks;

import com.simibubi.create.content.redstone.displayLink.DisplayLinkContext;
import com.simibubi.create.content.redstone.displayLink.source.SingleLineDisplaySource;
import com.simibubi.create.content.redstone.displayLink.target.DisplayTargetStats;
import com.simibubi.create.foundation.gui.ModularGuiLineBuilder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.List;

/**
 * A display link reading a Sputnik probe shows one of the probe's Display nodes, as "label: value". The link's
 * settings pick the node by its place among the labels in alphabetical order.
 */
public class SputnikDisplaySource extends SingleLineDisplaySource {

    private static final String SELECTED = "Display";

    @Override
    protected MutableComponent provideLine(DisplayLinkContext context, DisplayTargetStats stats) {
        if (!(context.getSourceBlockEntity() instanceof SputnikBlockEntity sputnik))
            return EMPTY_LINE;
        String line = line(sputnik, context.sourceConfig().getInt(SELECTED));
        return line == null ? EMPTY_LINE : Component.literal(line);
    }

    /** The labels of the probe's Display nodes, in the order the settings list them. */
    public static List<String> labels(SputnikBlockEntity sputnik) {
        return sputnik.getDisplayBridge().keySet().stream().sorted().toList();
    }

    /** What a link set to the display at this place in {@link #labels} shows; null when there is none. */
    public static String line(SputnikBlockEntity sputnik, int index) {
        List<String> labels = labels(sputnik);
        if (index < 0 || index >= labels.size()) return null;
        String label = labels.get(index);
        String value = sputnik.getDisplayBridge().get(label);
        return label + ": " + (value != null ? value : "");
    }

    @Override
    protected boolean allowsLabeling(DisplayLinkContext context) {
        return true;
    }

    @Override
    protected String getTranslationKey() {
        return "sputnik";
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void initConfigurationWidgets(DisplayLinkContext context, ModularGuiLineBuilder builder, boolean isFirstLine) {
        super.initConfigurationWidgets(context, builder, isFirstLine);
        if (isFirstLine) return;
        if (!(context.getSourceBlockEntity() instanceof SputnikBlockEntity sputnik)) return;

        List<Component> options = new ArrayList<>();
        for (String label : labels(sputnik)) options.add(Component.literal(label));
        if (options.isEmpty()) options.add(Component.translatable("rocketnautics.display_source.sputnik.none"));

        builder.addSelectionScrollInput(0, 120, (si, l) -> si
                .forOptions(options)
                .titled(Component.translatable("rocketnautics.display_source.sputnik.pick")),
                SELECTED);
    }
}
