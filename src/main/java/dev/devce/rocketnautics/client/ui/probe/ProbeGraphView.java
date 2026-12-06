package dev.devce.rocketnautics.client.ui.probe;

import com.lowdragmc.kilagraph.graph.util.KGGraphView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.NodeAttribute;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.itemlibrary.ItemLibraryItem;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.itemlibrary.NodeModelLibraryItem;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.node.PortElement;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.ICustomNodeModel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * The probe editor's canvas: KilaGraph's view, plus the probe's live values beside each port, and pinned nodes: a
 * right-click on a node pins its type, and pinned types head the Add Node list.
 */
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

    /** LDLib2's canvas menu, plus Pin/Unpin for the selected nodes' types; and it readies the pinned list for Add Node. */
    @Override
    protected TreeBuilder.Menu createMenu(float x, float y) {
        TreeBuilder.Menu menu = super.createMenu(x, y);
        showPinnedInLibrary();
        if (isReadOnly()) return menu;
        List<String> types = selectedNodeTypes();
        if (!types.isEmpty()) {
            menu.crossLine();
            for (String type : types) {
                String key = ProbePins.isPinned(type) ? "rocketnautics.probe_editor.unpin" : "rocketnautics.probe_editor.pin";
                menu.leaf(Component.translatable(key, Component.translatable(type)), () -> ProbePins.toggle(type));
            }
        }
        return menu;
    }

    /** The canvas menu at a point, as a right-click there opens it (for the client smoke test). */
    public TreeBuilder.Menu menuAt(float x, float y) {
        return createMenu(x, y);
    }

    /**
     * Puts the pinned node types at the top of the Add Node list (LDLib2's recommendation section). LDLib2 clears it
     * each time the list closes, and fills it with port matches when a wire is dropped, so this runs per menu.
     */
    public void showPinnedInLibrary() {
        Map<String, ItemLibraryItem> byType = new HashMap<>();
        itemLibrary.getAllItems().forEach(item -> {
            if (item instanceof NodeModelLibraryItem node) byType.putIfAbsent(node.getSearchableName(), node);
        });
        var pinned = TreeBuilder.<ItemLibraryItem, Void>start(
                new ItemLibraryItem().setDisplayName(Component.translatable("rocketnautics.probe_editor.pinned")));
        boolean any = false;
        for (String type : ProbePins.all()) {
            ItemLibraryItem item = byType.get(type);
            if (item != null) {
                pinned.leaf(item, null);
                any = true;
            }
        }
        itemLibrary.setRecommendationRoot(any ? pinned.build() : null);
    }

    /** Node names of the selected nodes, as the Add Node list knows them. */
    private List<String> selectedNodeTypes() {
        var types = new LinkedHashSet<String>();
        for (var model : getSelected()) {
            if (model instanceof ICustomNodeModel custom && custom.getNode() != null) {
                NodeAttribute attribute = custom.getNode().getClass().getAnnotation(NodeAttribute.class);
                if (attribute != null) types.add(attribute.name());
            }
        }
        return List.copyOf(types);
    }
}
