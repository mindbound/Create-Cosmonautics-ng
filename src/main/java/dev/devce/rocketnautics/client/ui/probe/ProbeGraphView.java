package dev.devce.rocketnautics.client.ui.probe;

import com.lowdragmc.kilagraph.graph.util.KGGraphView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.node.PortElement;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

/** The probe editor's canvas: KilaGraph's view, plus the probe's live values beside each port. */
public class ProbeGraphView extends KGGraphView {

    private static final String LIVE_VALUE = "rocketnautics_live_value";
    private static final int LIVE_VALUE_COLOR = 0xFF7FE0C8;

    /**
     * Shows {@code values} (text by node uid, then port id) beside the ports they belong to, and clears ports
     * that have none. Elements the view rebuilt since the last call simply get a new label.
     */
    public void applyLiveValues(CompoundTag values) {
        select(".__port__", PortElement.class).forEach(portElement -> {
            var port = portElement.getModel();
            if (port == null || port.getNodeModel() == null) return;
            String uid = port.getNodeModel().getUid().toString();
            String text = values.contains(uid) && values.getCompound(uid).contains(port.getPortId())
                    ? values.getCompound(uid).getString(port.getPortId()) : null;

            Label label = null;
            for (var child : portElement.getChildren()) {
                if (child instanceof Label l && l.hasClass(LIVE_VALUE)) {
                    label = l;
                    break;
                }
            }
            if (text == null) {
                if (label != null) portElement.removeChild(label);
                return;
            }
            if (label == null) {
                label = new Label();
                label.addClass(LIVE_VALUE);
                label.textStyle(style -> style.textColor(LIVE_VALUE_COLOR).adaptiveWidth(true));
                portElement.addChild(label);
            }
            if (!text.equals(label.getValue() == null ? null : label.getValue().getString())) {
                label.setValue(Component.literal(text));
            }
        });
    }
}
