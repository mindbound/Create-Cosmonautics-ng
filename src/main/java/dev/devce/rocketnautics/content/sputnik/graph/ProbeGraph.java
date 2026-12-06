package dev.devce.rocketnautics.content.sputnik.graph;

import com.lowdragmc.kilagraph.blueprint.BlueprintGraph;
import com.lowdragmc.kilagraph.graph.type.KGTypeHandles;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.graph.GraphNodeRegistry;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.Node;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.node.NodeAttribute;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.type.TypeHandle;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.type.TypeHandles;
import dev.devce.rocketnautics.RocketNautics;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The Sputnik probe's graph: LDLib2's editor and model, run by KilaGraph's executor.
 *
 * <p>A probe offers our own nodes (this graph's registry) plus the part of KilaGraph's blueprint library that
 * only computes: math, logic, vectors, quaternions, strings, collections and flow. KilaGraph's {@code mc/*}
 * nodes (they read any block or entity in the world, and set blocks, hurt entities, give items) and its
 * {@code ui/*} nodes are left out: on a probe they would be cheats or meaningless.</p>
 */
public class ProbeGraph extends BlueprintGraph {

    public static final GraphNodeRegistry NODE_REGISTRY =
            GraphNodeRegistry.create(ResourceLocation.fromNamespaceAndPath(RocketNautics.MODID, "sputnik_probe"),
                    ProbeGraph.class);

    /** Top-level KilaGraph node groups a probe may use. */
    private static final Set<String> KILAGRAPH_GROUPS = Set.of(
            "math", "logic", "compare", "convert", "bitwise", "vector", "quaternion",
            "string", "list", "map", "optional", "flow", "exec");

    /** KilaGraph nodes left out even though their group is allowed. Print writes to the server log every run. */
    private static final Set<String> EXCLUDED_NODES = Set.of("exec_print");

    private static volatile List<Class<? extends Node>> supportNodes;

    public static List<Class<? extends Node>> probeNodes() {
        var nodes = supportNodes;
        if (nodes == null) {
            var list = new ArrayList<Class<? extends Node>>(NODE_REGISTRY.getNodeClasses());
            for (var cls : BlueprintGraph.NODE_REGISTRY.getNodeClasses()) {
                var attribute = cls.getAnnotation(NodeAttribute.class);
                if (attribute == null || EXCLUDED_NODES.contains(attribute.name())) continue;
                String group = attribute.group();
                int slash = group.indexOf('/');
                String top = slash < 0 ? group : group.substring(0, slash);
                if (KILAGRAPH_GROUPS.contains(top)) list.add(cls);
            }
            supportNodes = nodes = List.copyOf(list);
        }
        return nodes;
    }

    @Override
    public List<Class<? extends Node>> getSupportNodes() {
        return probeNodes();
    }

    /** Value types a probe's constants, variables and pins use: no world objects. */
    @Override
    public List<TypeHandle> getSupportTypes() {
        return List.of(
                TypeHandles.BOOL, TypeHandles.INT, TypeHandles.LONG, TypeHandles.FLOAT, TypeHandles.DOUBLE,
                TypeHandles.STRING, TypeHandles.COLOR,
                KGTypeHandles.VEC2, KGTypeHandles.VEC3, KGTypeHandles.VEC4, KGTypeHandles.VECTOR, KGTypeHandles.QUAT,
                KGTypeHandles.LIST, KGTypeHandles.MAP);
    }

    @Override
    protected com.lowdragmc.lowdraglib2.nodegraphtookit.model.graph.CustomGraphModelImpl createGraphModel() {
        return new ProbeGraphModel(this);
    }

    /** True when every node in the graph is one a probe offers. A save from a client is refused otherwise. */
    public boolean usesOnlyProbeNodes() {
        var allowed = probeNodes();
        for (var model : graphModel.getNodeModels()) {
            if (model instanceof com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.ICustomNodeModel custom
                    && !allowed.contains(custom.getNode().getClass())) {
                return false;
            }
        }
        return true;
    }

    public CompoundTag save(HolderLookup.Provider registries) {
        return graphModel.serializeNBT(registries);
    }

    public static ProbeGraph load(HolderLookup.Provider registries, CompoundTag tag) {
        var graph = new ProbeGraph();
        graph.graphModel.deserializeNBT(registries, tag);
        return graph;
    }
}
