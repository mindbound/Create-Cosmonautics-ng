package dev.devce.rocketnautics.content.sputnik.storage;

import dev.devce.rocketnautics.content.blocks.SputnikBlockEntity;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The probes loaded on the server, by probe ID. A probe that starts ticking with an ID another loaded probe already
 * has is a copy (a Ctrl+pick-block item, a duplicated item, a schematic): it takes a new ID with a copy of the
 * program. A probe that was broken and placed again, or moved with its ship, finds its ID free and keeps it.
 */
public final class LoadedProbes {

    private static final Map<Integer, SputnikBlockEntity> BY_ID = new ConcurrentHashMap<>();

    private LoadedProbes() {}

    /** Whether a probe other than this one, still in its world, has this ID. */
    public static boolean takenByAnother(SputnikBlockEntity probe, int id) {
        var other = BY_ID.get(id);
        if (other == null || other == probe) return false;
        var level = other.getLevel();
        boolean alive = !other.isRemoved() && level != null && probe.getLevel() != null
                && level.getServer() == probe.getLevel().getServer()
                && level.isLoaded(other.getBlockPos()) && level.getBlockEntity(other.getBlockPos()) == other;
        if (!alive) BY_ID.remove(id, other);
        return alive;
    }

    public static void claim(SputnikBlockEntity probe, int id) {
        BY_ID.put(id, probe);
    }

    public static void release(SputnikBlockEntity probe, int id) {
        BY_ID.remove(id, probe);
    }
}
