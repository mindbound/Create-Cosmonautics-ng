package dev.devce.rocketnautics.lua;

import org.luaj.vm2.Globals;
import org.luaj.vm2.LuaError;
import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.lib.OneArgFunction;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * {@code require} for a {@link LuaSandbox}: loads Lua modules only from files under the given folders, never Java
 * classes (LuaJ's own {@code require} can load any Java class that is a Lua function, which escapes the sandbox).
 * Module {@code a.b} is the file {@code a/b.lua}; the folders are searched in order. Names are letters, digits and
 * underscores separated by dots, so a module can't name a path outside its folder; a link that leads outside is
 * refused too. Source text only, no precompiled chunks. Each module runs once per Globals, as in Lua.
 */
public final class FolderRequire extends OneArgFunction {

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)*");
    private static final long MAX_BYTES = 1 << 20;
    /** Marks a module that is loading, to catch modules requiring each other. */
    private static final LuaValue LOADING = new LuaTable();

    private final Globals globals;
    private final List<Path> folders;
    private final LuaTable loaded = new LuaTable();

    private FolderRequire(Globals globals, List<Path> folders) {
        this.globals = globals;
        this.folders = folders;
    }

    /** Sets {@code require} in these globals to load modules from these folders. */
    public static void install(Globals globals, Path... folders) {
        List<Path> list = new ArrayList<>();
        for (Path folder : folders) list.add(folder.toAbsolutePath().normalize());
        globals.set("require", new FolderRequire(globals, List.copyOf(list)));
    }

    @Override
    public LuaValue call(LuaValue arg) {
        String name = arg.checkjstring();
        LuaValue cached = loaded.rawget(name);
        if (cached == LOADING) throw new LuaError("module '" + name + "' requires itself (directly or through others)");
        if (!cached.isnil()) return cached;
        if (!NAME.matcher(name).matches()) {
            throw new LuaError("bad module name '" + name + "': use letters, digits and _, with dots between folders");
        }
        String relative = name.replace('.', '/') + ".lua";
        Path file = find(relative);
        if (file == null) throw new LuaError("module '" + name + "' not found (looked for " + relative + ")");

        loaded.rawset(name, LOADING);
        boolean done = false;
        try {
            LuaValue chunk;
            try (InputStream in = Files.newInputStream(file)) {
                chunk = globals.load(in, "@" + relative, "t", globals);
            } catch (IOException e) {
                throw new LuaError("module '" + name + "' could not be read: " + e.getMessage());
            }
            LuaValue result = chunk.call(LuaValue.valueOf(name));
            if (result.isnil()) result = LuaValue.TRUE;
            loaded.rawset(name, result);
            done = true;
            return result;
        } finally {
            if (!done) loaded.rawset(name, NIL);
        }
    }

    private Path find(String relative) {
        for (Path folder : folders) {
            Path file = folder.resolve(relative).normalize();
            if (!file.startsWith(folder) || !Files.isRegularFile(file)) continue;
            try {
                if (!file.toRealPath().startsWith(folder.toRealPath())) continue;
                if (Files.size(file) > MAX_BYTES) throw new LuaError("module file " + relative + " is over 1 MiB");
            } catch (IOException e) {
                continue;
            }
            return file;
        }
        return null;
    }
}
