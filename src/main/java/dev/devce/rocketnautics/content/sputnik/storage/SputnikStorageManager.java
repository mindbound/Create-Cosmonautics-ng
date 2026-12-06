package dev.devce.rocketnautics.content.sputnik.storage;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public final class SputnikStorageManager {
    private static final Logger LOGGER = LoggerFactory.getLogger(SputnikStorageManager.class);
    private static final Object LOCK = new Object();

    public static Path getBaseDir(MinecraftServer server) {
        Path path = server.getWorldPath(LevelResource.ROOT).resolve("sputnik");
        try {
            Files.createDirectories(path);
        } catch (IOException e) {
            LOGGER.error("Failed to create sputnik base directory", e);
        }
        return path;
    }

    public static Path getSatelliteDir(MinecraftServer server, int sputnikId) {
        Path path = getBaseDir(server).resolve("sp" + sputnikId);
        try {
            Files.createDirectories(path);
        } catch (IOException e) {
            LOGGER.error("Failed to create sputnik satellite directory: sp" + sputnikId, e);
        }
        return path;
    }

    public static int allocateId(MinecraftServer server) {
        synchronized (LOCK) {
            Path counterFile = getBaseDir(server).resolve("id_counter.dat");
            int currentId = 1;

            if (Files.exists(counterFile)) {
                try {
                    String str = Files.readString(counterFile, StandardCharsets.UTF_8).trim();
                    currentId = Integer.parseInt(str);
                } catch (Exception ignored) {}
            }

            int allocated = currentId;
            try {
                Files.writeString(counterFile, String.valueOf(currentId + 1), StandardCharsets.UTF_8);
            } catch (IOException e) {
                LOGGER.error("Failed to update sputnik id counter", e);
            }
            return allocated;
        }
    }

    /** Copies everything saved for one probe (its program) to another probe ID. */
    public static void copyProbe(MinecraftServer server, int fromId, int toId) {
        synchronized (LOCK) {
            Path from = getSatelliteDir(server, fromId);
            Path to = getSatelliteDir(server, toId);
            try (var files = Files.list(from)) {
                for (Path file : (Iterable<Path>) files::iterator) {
                    if (Files.isRegularFile(file) && !file.getFileName().toString().endsWith(".tmp")) {
                        Files.copy(file, to.resolve(file.getFileName()), StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            } catch (IOException e) {
                LOGGER.error("Failed to copy sputnik sp" + fromId + " to sp" + toId, e);
            }
        }
    }

    /** Largest probe graph a client may send, compressed. */
    public static final int MAX_PROBE_GRAPH_BYTES = 1 << 20;
    /** Largest probe graph NBT read back, uncompressed. */
    private static final long MAX_PROBE_GRAPH_NBT = 16L << 20;

    /**
     * Saves a probe's graph as compressed NBT, in probe_graph.nbt. Written to a temporary file first, so a crash
     * mid-write keeps the previous graph. (A graph.json.gz beside it is from the old ImGui editor: nothing reads it.)
     */
    public static void saveProbeGraph(MinecraftServer server, int sputnikId, CompoundTag graph) {
        synchronized (LOCK) {
            Path dir = getSatelliteDir(server, sputnikId);
            Path file = dir.resolve("probe_graph.nbt");
            Path tmp = dir.resolve("probe_graph.nbt.tmp");
            try {
                NbtIo.writeCompressed(graph, tmp);
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException e) {
                LOGGER.error("Failed to save sputnik probe graph: sp" + sputnikId, e);
            }
        }
    }

    /** The probe graph saved for this probe, or null when it has none (it then runs nothing). */
    @org.jetbrains.annotations.Nullable
    public static CompoundTag loadProbeGraph(MinecraftServer server, int sputnikId) {
        synchronized (LOCK) {
            Path file = getSatelliteDir(server, sputnikId).resolve("probe_graph.nbt");
            if (!Files.exists(file)) return null;
            try {
                return NbtIo.readCompressed(file, NbtAccounter.create(MAX_PROBE_GRAPH_NBT));
            } catch (Exception e) {
                LOGGER.error("Failed to load sputnik probe graph: sp" + sputnikId, e);
                return null;
            }
        }
    }

    public static byte[] compressProbeGraph(CompoundTag graph) {
        var out = new ByteArrayOutputStream();
        try {
            NbtIo.writeCompressed(graph, out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    public static CompoundTag decompressProbeGraph(byte[] bytes) throws IOException {
        return NbtIo.readCompressed(new ByteArrayInputStream(bytes), NbtAccounter.create(MAX_PROBE_GRAPH_NBT));
    }
}
