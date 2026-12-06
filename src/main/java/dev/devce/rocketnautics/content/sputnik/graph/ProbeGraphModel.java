package dev.devce.rocketnautics.content.sputnik.graph;

import com.lowdragmc.kilagraph.graph.type.KGGraphModel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.graph.Graph;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.command.IGraphCommand;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.Capabilities;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.GraphElementModel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.AbstractNodeModel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.ConstantNodeModel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.ICustomNodeModel;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;

/**
 * KilaGraph's graph model, plus names on nodes: double-click a node's title to rename it.
 *
 * <p>LDLib2 renames only subgraph nodes and portals. A node keeps its name in its persisted {@code name}, which
 * is empty until renamed, but its title is set from the node type whenever it loads. So every node is made
 * renamable as it joins the graph, and a named node's title is set from its name after each editor command
 * and after loading.</p>
 */
public class ProbeGraphModel extends KGGraphModel {

    public ProbeGraphModel(Graph graph) {
        super(graph);
    }

    private static boolean isNameable(GraphElementModel model) {
        return model instanceof AbstractNodeModel && (model instanceof ICustomNodeModel || model instanceof ConstantNodeModel);
    }

    @Override
    protected void registerElement(GraphElementModel model) {
        super.registerElement(model);
        if (isNameable(model)) model.setCapability(Capabilities.RENAMABLE, true);
    }

    @Override
    public void onCommandExecuted(IGraphCommand command) {
        super.onCommandExecuted(command);
        applyNames();
    }

    @Override
    public void deserializeAdditionalNBT(Tag tag, HolderLookup.Provider provider) {
        super.deserializeAdditionalNBT(tag, provider);
        applyNames();
    }

    /** Shows each named node's name as its title, and a node whose name was cleared under its type's title. */
    public void applyNames() {
        for (var model : getNodeModels()) {
            if (!isNameable(model)) continue;
            String name = model.getName();
            if (name != null && !name.isBlank()) {
                var title = Component.literal(name);
                if (!title.equals(model.getTitle())) model.setTitle(title);
            } else if (model instanceof ICustomNodeModel custom && custom.getNode() != null) {
                var title = custom.getNode().getDisplayName();
                if (!title.equals(model.getTitle())) model.setTitle(title);
            }
        }
    }
}
