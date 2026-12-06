package dev.devce.rocketnautics.content.sputnik.graph.node;

import com.lowdragmc.kilagraph.graph.core.AnnotatedNode;
import com.lowdragmc.kilagraph.graph.core.Option;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.NodeAttribute;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.type.TypeHandles;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.definition.IPortDefinitionContext;
import dev.devce.rocketnautics.content.blocks.SputnikBlockEntity;
import dev.devce.rocketnautics.content.sputnik.graph.ProbeGraph;
import dev.devce.rocketnautics.content.sputnik.graph.ProbeValues;

import java.util.Map;
import java.util.function.Function;

/**
 * Shows a value: in the editor, and on a Create display link reading the probe (as "label: value").
 * Takes a value of any type.
 */
@NodeAttribute(name = "sputnik_display", group = "sputnik_probe/sputnik_outputs", graphTypes = ProbeGraph.class)
public class DisplayNode extends AnnotatedNode implements ProbeOutputNode {

    /** Bridge key prefix for an unlabelled display. */
    public static final String UNLABELLED = "display";

    @Option(display = "Label") public String label = "";

    @Override
    protected void onDefineDynamicPorts(IPortDefinitionContext context) {
        context.addInputPort("value", TypeHandles.UNKNOWN);
    }

    @Override
    public void output(SputnikBlockEntity probe, Function<String, Object> inputs, Map<String, String> shownInEditor) {
        String text = ProbeValues.format(inputs.apply("value"));
        shownInEditor.put("value", text);
        String key = optionValue("label", String.class, "");
        probe.getDisplayBridge().put(key == null || key.isBlank() ? UNLABELLED : key.trim(), text);
    }

    @Override
    public boolean isThreadSafe() {
        return false;
    }
}
