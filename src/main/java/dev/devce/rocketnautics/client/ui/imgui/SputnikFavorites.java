package dev.devce.rocketnautics.client.ui.imgui;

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
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Node types the player pinned to the top of the editor's Add menus. Kept per player, not per world, in
 * {@code config/rocketnautics/sputnik_favorites.json}, and written at once on every change, so pins survive closing
 * the world and restarting the game. (The old WebsNodeLib editor kept its favorites in memory only.)
 */
public final class SputnikFavorites {
    private static final Logger LOGGER = LoggerFactory.getLogger(SputnikFavorites.class);
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Set<String> favorites;

    private SputnikFavorites() {}

    private static Path file() {
        Path base;
        try {
            base = FMLPaths.CONFIGDIR.get();
        } catch (Throwable t) {
            base = Path.of("config");
        }
        return base.resolve("rocketnautics").resolve("sputnik_favorites.json");
    }

    private static Set<String> get() {
        if (favorites == null) {
            favorites = new LinkedHashSet<>();
            Path f = file();
            if (Files.exists(f)) {
                try {
                    List<String> list = GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8),
                            new TypeToken<List<String>>() {}.getType());
                    if (list != null) favorites.addAll(list);
                } catch (Exception e) {
                    LOGGER.warn("Couldn't read Sputnik favorites from {}", f, e);
                }
            }
        }
        return favorites;
    }

    public static boolean isFavorite(String typeId) {
        return get().contains(typeId);
    }

    /** Node types in the order they were pinned. */
    public static List<String> all() {
        return new ArrayList<>(get());
    }

    public static void toggle(String typeId) {
        Set<String> set = get();
        if (!set.remove(typeId)) {
            set.add(typeId);
        }
        save();
    }

    private static void save() {
        Path f = file();
        try {
            Files.createDirectories(f.getParent());
            Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
            Files.writeString(tmp, GSON.toJson(new ArrayList<>(get())), StandardCharsets.UTF_8);
            Files.move(tmp, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            LOGGER.warn("Couldn't save Sputnik favorites to {}", f, e);
        }
    }
}
