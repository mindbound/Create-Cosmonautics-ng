package dev.devce.rocketnautics.client.ui.probe;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Node types the player pinned to the top of the probe editor's Add Node list, by node name (as {@code
 * sputnik_altitude}). Kept per player, not per world, in {@code config/rocketnautics/probe_pinned_nodes.json}, and
 * written at once on every change. The ImGui editor keeps its own pins (SputnikFavorites): its node types differ.
 */
public final class ProbePins {

    private static final Logger LOGGER = LoggerFactory.getLogger(ProbePins.class);
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Set<String> pins;

    private ProbePins() {}

    static Path file() {
        Path base;
        try {
            base = FMLPaths.CONFIGDIR.get();
        } catch (Throwable t) {
            base = Path.of("config");
        }
        return base.resolve("rocketnautics").resolve("probe_pinned_nodes.json");
    }

    private static Set<String> get() {
        if (pins == null) {
            pins = new LinkedHashSet<>();
            Path f = file();
            if (Files.exists(f)) {
                try {
                    List<String> list = GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), new TypeToken<List<String>>() {}.getType());
                    if (list != null) pins.addAll(list);
                } catch (Exception e) {
                    LOGGER.warn("Couldn't read the probe editor's pinned nodes from {}", f, e);
                }
            }
        }
        return pins;
    }

    public static boolean isPinned(String nodeType) {
        return get().contains(nodeType);
    }

    /** Pinned node types, in the order they were pinned. */
    public static List<String> all() {
        return new ArrayList<>(get());
    }

    public static void toggle(String nodeType) {
        Set<String> set = get();
        if (!set.remove(nodeType)) set.add(nodeType);
        save();
    }

    private static void save() {
        Path f = file();
        try {
            Files.createDirectories(f.getParent());
            Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
            Files.writeString(tmp, GSON.toJson(new ArrayList<>(get())), StandardCharsets.UTF_8);
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            LOGGER.warn("Couldn't save the probe editor's pinned nodes to {}", f, e);
        }
    }
}
