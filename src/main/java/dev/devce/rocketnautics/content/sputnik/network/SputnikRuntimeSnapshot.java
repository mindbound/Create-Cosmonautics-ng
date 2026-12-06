package dev.devce.rocketnautics.content.sputnik.network;

import dev.devce.rocketnautics.content.sputnik.model.SputnikGraph;
import dev.devce.rocketnautics.content.sputnik.model.SputnikNode;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.HashMap;
import java.util.Map;

/**
 * Node outputs from a probe's last server run, packed for the editor. The editor runs only the nodes that are safe
 * to run on the client and takes every other node's outputs from here (see {@link SputnikGraph#evaluatePreview}).
 */
public final class SputnikRuntimeSnapshot {
    /** Client side: the latest snapshot per probe position, filled by {@link SputnikRuntimePayload}. */
    private static final Map<BlockPos, Map<Integer, Map<String, Object>>> CLIENT_CACHE = new HashMap<>();
    private static final Map<BlockPos, CompoundTag> RAW_CLIENT_CACHE = new HashMap<>();

    private SputnikRuntimeSnapshot() {}

    public static CompoundTag capture(SputnikGraph graph) {
        CompoundTag tag = new CompoundTag();
        for (SputnikNode node : graph.getNodes()) {
            if (node.getRuntimeOutputs().isEmpty()) continue;
            CompoundTag nodeTag = new CompoundTag();
            for (Map.Entry<String, Object> e : node.getRuntimeOutputs().entrySet()) {
                Object v = e.getValue();
                if (v instanceof Boolean b) {
                    nodeTag.putBoolean(e.getKey(), b);
                } else if (v instanceof Number n) {
                    nodeTag.putDouble(e.getKey(), n.doubleValue());
                } else if (v instanceof String s) {
                    nodeTag.putString(e.getKey(), s);
                }
            }
            if (!nodeTag.isEmpty()) {
                tag.put(Integer.toString(node.getId()), nodeTag);
            }
        }
        return tag;
    }

    public static Map<Integer, Map<String, Object>> read(CompoundTag tag) {
        Map<Integer, Map<String, Object>> result = new HashMap<>();
        for (String key : tag.getAllKeys()) {
            int nodeId;
            try {
                nodeId = Integer.parseInt(key);
            } catch (NumberFormatException e) {
                continue;
            }
            CompoundTag nodeTag = tag.getCompound(key);
            Map<String, Object> outputs = new HashMap<>();
            for (String pin : nodeTag.getAllKeys()) {
                Tag t = nodeTag.get(pin);
                if (t instanceof ByteTag b) {
                    outputs.put(pin, b.getAsByte() != 0);
                } else if (t instanceof NumericTag n) {
                    outputs.put(pin, n.getAsDouble());
                } else if (t instanceof StringTag s) {
                    outputs.put(pin, s.getAsString());
                }
            }
            result.put(nodeId, outputs);
        }
        return result;
    }

    public static void storeOnClient(BlockPos pos, CompoundTag tag) {
        CLIENT_CACHE.put(pos.immutable(), read(tag));
        RAW_CLIENT_CACHE.put(pos.immutable(), tag);
    }

    /** The last snapshot as received: the LDLib2 probe editor's values are text keyed by node uid, then port id. */
    public static CompoundTag getRawOnClient(BlockPos pos) {
        return pos == null ? new CompoundTag() : RAW_CLIENT_CACHE.getOrDefault(pos, new CompoundTag());
    }

    public static Map<Integer, Map<String, Object>> getOnClient(BlockPos pos) {
        return pos == null ? Map.of() : CLIENT_CACHE.getOrDefault(pos, Map.of());
    }

    public static void clearOnClient(BlockPos pos) {
        if (pos != null) {
            CLIENT_CACHE.remove(pos);
            RAW_CLIENT_CACHE.remove(pos);
        }
    }
}
