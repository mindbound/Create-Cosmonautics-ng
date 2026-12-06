package dev.devce.rocketnautics.lua;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.luaj.vm2.Globals;
import org.luaj.vm2.LuaError;
import org.luaj.vm2.LuaValue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The sandbox a cartridge runs in: modules from its own folder only, a clock-only os. */
class FolderRequireTest {

    @TempDir Path temp;

    private Globals cartridge(Path dir) {
        Globals g = LuaSandbox.createSandboxedGlobals();
        LuaSandbox.installTimeOnlyOs(g);
        FolderRequire.install(g, dir, dir.resolve("assets"));
        return g;
    }

    private static LuaValue run(Globals g, String code) {
        return g.load(code, "test").call();
    }

    @Test
    void loadsModulesFromTheCartridgeOnce() throws IOException {
        Path dir = Files.createDirectories(temp.resolve("cart"));
        Files.createDirectories(dir.resolve("lib"));
        Files.createDirectories(dir.resolve("assets"));
        Files.writeString(dir.resolve("lib/util.lua"), "count = (count or 0) + 1\nlocal M = {}\nfunction M.twice(x) return 2 * x end\nreturn M\n");
        Files.writeString(dir.resolve("assets/extra.lua"), "return 'from assets'\n");
        Files.writeString(dir.resolve("plain.lua"), "loaded_plain = true\n");
        Globals g = cartridge(dir);

        assertEquals(42, run(g, "return require('lib.util').twice(21)").checkint());
        assertEquals(1, run(g, "require('lib.util'); require('lib.util'); return count").checkint());
        assertEquals("from assets", run(g, "return require('extra')").checkjstring());
        assertTrue(run(g, "return require('plain')").toboolean(), "a module returning nothing gives true");
    }

    @Test
    void refusesEverythingOutsideTheCartridge() throws IOException {
        Path dir = Files.createDirectories(temp.resolve("cart"));
        Files.writeString(temp.resolve("outside.lua"), "return 'escaped'\n");
        Globals g = cartridge(dir);

        for (String name : new String[] {"../outside", "..outside", "/outside", "outside", "a..b", "x/../../outside",
                "org.luaj.vm2.lib.jse.LuajavaLib", "org.luaj.vm2.lib.jse.JseIoLib"}) {
            assertThrows(LuaError.class, () -> run(g, "return require('" + name + "')"), name);
        }
    }

    @Test
    void refusesALinkLeadingOutside() throws IOException {
        Path dir = Files.createDirectories(temp.resolve("cart"));
        Files.writeString(temp.resolve("secret.lua"), "return 'escaped'\n");
        try {
            Files.createSymbolicLink(dir.resolve("link.lua"), temp.resolve("secret.lua"));
        } catch (UnsupportedOperationException | IOException e) {
            return; // no symbolic links on this file system
        }
        Globals g = cartridge(dir);
        assertThrows(LuaError.class, () -> run(g, "return require('link')"));
    }

    @Test
    void reportsModulesRequiringEachOther() throws IOException {
        Path dir = Files.createDirectories(temp.resolve("cart"));
        Files.writeString(dir.resolve("a.lua"), "return require('b')\n");
        Files.writeString(dir.resolve("b.lua"), "return require('a')\n");
        Globals g = cartridge(dir);
        LuaError e = assertThrows(LuaError.class, () -> run(g, "return require('a')"));
        assertTrue(e.getMessage().contains("requires itself"), e.getMessage());
    }

    @Test
    void osHasOnlyTheClock() {
        Globals g = cartridge(temp);
        assertTrue(run(g, "return os.time()").isnumber());
        assertTrue(run(g, "return os.clock()").isnumber());
        assertTrue(run(g, "return os.date('%Y')").isstring());
        for (String name : new String[] {"execute", "exit", "getenv", "remove", "rename", "tmpname", "setlocale"}) {
            assertTrue(run(g, "return os." + name).isnil(), "os." + name);
        }
        for (String name : new String[] {"io", "luajava", "package", "debug", "dofile", "loadfile"}) {
            assertTrue(g.get(name).isnil(), name);
        }
    }
}
