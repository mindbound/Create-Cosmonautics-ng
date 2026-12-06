package dev.devce.rocketnautics.content.sputnik.network;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

import java.util.HashMap;
import java.util.Map;

/**
 * Client side: the node values from a probe's last server run, as {@link SputnikRuntimePayload} brought them,
 * for the open probe editor. Text keyed by node uid, then port id.
 */
public final class SputnikRuntimeSnapshot {
    private static final Map<BlockPos, CompoundTag> CLIENT_CACHE = new HashMap<>();

    private SputnikRuntimeSnapshot() {}

    public static void storeOnClient(BlockPos pos, CompoundTag tag) {
        CLIENT_CACHE.put(pos.immutable(), tag);
    }

    /** The last values received for the probe at this position; empty when none came yet. */
    public static CompoundTag getRawOnClient(BlockPos pos) {
        return pos == null ? new CompoundTag() : CLIENT_CACHE.getOrDefault(pos, new CompoundTag());
    }

    public static void clearOnClient(BlockPos pos) {
        if (pos != null) CLIENT_CACHE.remove(pos);
    }
}
