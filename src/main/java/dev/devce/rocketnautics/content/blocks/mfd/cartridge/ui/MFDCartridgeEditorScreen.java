package dev.devce.rocketnautics.content.blocks.mfd.cartridge.ui;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.SplitView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Tab;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TabView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextArea;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.elements.codeeditor.CodeEditor;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.style.StylesheetManager;
import dev.devce.rocketnautics.content.blocks.mfd.cartridge.CartridgeManager;
import dev.devce.rocketnautics.content.blocks.mfd.cartridge.CartridgeManager.CartridgeMetadata;
import dev.devce.rocketnautics.lua.FolderRequire;
import dev.devce.rocketnautics.lua.LuaSandbox;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.FlexWrap;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;
import org.luaj.vm2.Globals;
import org.luaj.vm2.LuaError;
import org.luaj.vm2.LuaValue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The cartridge studio, on LDLib2's UI: the cartridge's files on the left, open files in tabs with a Lua code editor,
 * and a console with a Lua prompt below. Ctrl+S saves the open file, F5 checks its syntax; every changed file is
 * saved when the studio closes. Files added to the folder outside the game appear within two seconds; files
 * dropped onto the window are copied into the cartridge (Lua beside main.lua,
 * the rest into assets). The prompt runs in the sandbox a cartridge runs in.
 */
public class MFDCartridgeEditorScreen extends ModularUIScreen {

    private static final int BACKGROUND = 0xFF1E2026;
    private static final int PANEL = 0xFF25282F;
    private static final int SELECTED = 0xFF2F4A6E;
    private static final int TEXT = 0xFFE6E6E6;
    private static final int DIM = 0xFF8A8F98;
    private static final int OK = 0xFF64FF8C;
    private static final int WARN = 0xFFFFC850;
    private static final int ERROR = 0xFFFF5A5A;
    private static final int INFO = 0xFF78C8FF;
    private static final int RESULT = 0xFF78DCFF;
    private static final int MAX_LOG_LINES = 300;
    private static final long MAX_EDITABLE_BYTES = 1 << 20;
    private static final Set<String> TEXT_EXTENSIONS = Set.of("lua", "txt", "json", "md");
    private static final Pattern SCRIPT_NAME = Pattern.compile("[A-Za-z0-9_-]+(/[A-Za-z0-9_-]+)*(\\.lua)?");
    private static final String NEW_SCRIPT = "local M = {}\n\nfunction M.init()\nend\n\nfunction M.update()\nend\n\nreturn M\n";

    /** A file open in a tab. */
    private static final class OpenFile {
        final Path path;
        final Tab tab = new Tab();
        final CodeEditor editor = new CodeEditor();
        final boolean crlf;
        String saved;

        OpenFile(Path path, String content) {
            this.path = path;
            this.crlf = content.contains("\r\n");
            this.saved = content.replace("\r\n", "\n");
        }

        String text() {
            return String.join("\n", editor.getValue());
        }

        boolean dirty() {
            return !text().equals(saved);
        }
    }

    private final String cartridgeId;
    private final Path cartridgeDir;
    private final UIElement root;
    private final ScrollerView fileList = new ScrollerView();
    private final TabView tabs = new TabView();
    private final Label noFileOpen = new Label();
    private final ScrollerView console = new ScrollerView();
    private final TextField prompt = new TextField();
    private final Label status = new Label();
    private final List<OpenFile> openFiles = new ArrayList<>();
    private final List<Path> files = new ArrayList<>();
    @Nullable private Globals promptGlobals;
    private long savedAt;
    private boolean showingSaved;
    private int ticks;

    public MFDCartridgeEditorScreen(String cartridgeId, InteractionHand hand) {
        this(cartridgeId != null && !cartridgeId.isEmpty() ? cartridgeId : "default", new UIElement());
    }

    private MFDCartridgeEditorScreen(String cartridgeId, UIElement root) {
        super(new ModularUI(UI.of(root, StylesheetManager.GDP)).shouldCloseOnKeyInventory(false),
                Component.literal("MFD Cartridge Studio - " + cartridgeId));
        this.cartridgeId = cartridgeId;
        this.cartridgeDir = CartridgeManager.getCartridgeDir(cartridgeId);
        this.root = root;
        build();

        log("INFO", "Cartridge studio for [" + cartridgeId + "]", OK);
        log("INFO", "Folder: " + cartridgeDir.toAbsolutePath(), DIM);
        refreshFiles();
        Path main = cartridgeDir.resolve("main.lua");
        if (Files.exists(main)) {
            open(main);
        } else {
            files.stream().filter(MFDCartridgeEditorScreen::isText).findFirst().ifPresent(this::open);
        }
    }

    // ---- Layout --------------------------------------------------------------------------------------------

    private void build() {
        root.layout(l -> l.widthPercent(100).heightPercent(100).flexDirection(FlexDirection.COLUMN));
        root.style(s -> s.background(new ColorRectTexture(BACKGROUND)));

        // Wraps onto a second row when the window is narrow (large GUI scales).
        UIElement toolbar = new UIElement().layout(l -> l.widthPercent(100).heightAuto().paddingAll(1).gapAll(2)
                .flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).alignItems(AlignItems.CENTER));
        toolbar.style(s -> s.background(new ColorRectTexture(PANEL)));
        toolbar.addChildren(
                button("Save", "Save the open file (Ctrl+S)", () -> ifOpen(this::save)),
                button("Save all", "Save every changed file", this::saveAll),
                button("New script", "Create a Lua file in the cartridge", this::askNewScript),
                button("Close", "Close the open file (saves it first)", this::closeCurrent),
                button("Delete", "Delete the open file from disk", this::askDelete),
                button("Check", "Check the open file's Lua syntax (F5)", () -> ifOpen(this::checkSyntax)),
                button("Properties", "Title, author, version and description", this::showProperties),
                button("Folder", "Open the cartridge folder (files added there show up here by themselves)",
                        () -> Util.getPlatform().openFile(cartridgeDir.toFile())));
        status.textStyle(s -> s.adaptiveWidth(true).textColor(OK));
        status.setValue(Component.empty());
        toolbar.addChild(status);

        Label id = new Label();
        id.textStyle(s -> s.adaptiveHeight(true).textColor(DIM));
        id.setValue(Component.literal(cartridgeId + "/"));
        id.layout(l -> l.widthPercent(100).paddingAll(2));
        fileList.layout(l -> l.widthPercent(100).flex(1));
        fileList.viewContainer(v -> v.layout(l -> l.gapAll(1).paddingAll(2)));
        UIElement left = new UIElement().layout(l -> l.widthPercent(100).heightPercent(100).flexDirection(FlexDirection.COLUMN));
        left.style(s -> s.background(new ColorRectTexture(PANEL)));
        left.addChildren(id, fileList);

        noFileOpen.textStyle(s -> s.textColor(DIM).textWrap(TextWrap.WRAP).adaptiveHeight(true));
        noFileOpen.setValue(Component.literal("No file open. Pick one on the left, or make one with New script."));
        noFileOpen.layout(l -> l.widthPercent(100).paddingAll(6));
        tabs.layout(l -> l.widthPercent(100).flex(1));
        tabs.tabContentContainer(c -> c.layout(l -> l.flex(1)));
        UIElement editorArea = new UIElement().layout(l -> l.widthPercent(100).heightPercent(100)
                .flexDirection(FlexDirection.COLUMN));
        editorArea.addChildren(noFileOpen, tabs);

        console.layout(l -> l.widthPercent(100).flex(1));
        console.viewContainer(v -> v.layout(l -> l.gapAll(0).paddingAll(2)));
        prompt.layout(l -> l.flex(1).height(14));
        prompt.addEventListener(UIEvents.KEY_DOWN, e -> {
            if (e.keyCode == GLFW.GLFW_KEY_ENTER || e.keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                runPrompt();
                e.stopPropagation();
            }
        });
        UIElement promptRow = new UIElement().layout(l -> l.widthPercent(100).height(16).gapAll(2).paddingAll(1)
                .flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER));
        Label promptLabel = new Label();
        promptLabel.textStyle(s -> s.adaptiveWidth(true).textColor(DIM));
        promptLabel.setValue(Component.literal("Lua >"));
        promptRow.addChildren(promptLabel, prompt, button("Run", "Run this in the cartridge sandbox (Enter)", this::runPrompt),
                button("Reset", "Forget the prompt's variables", () -> {
                    promptGlobals = null;
                    log("INFO", "Prompt reset.", DIM);
                }),
                button("Clear", "Clear the console", console::clearAllScrollViewChildren));
        UIElement bottom = new UIElement().layout(l -> l.widthPercent(100).heightPercent(100)
                .flexDirection(FlexDirection.COLUMN));
        bottom.style(s -> s.background(new ColorRectTexture(PANEL)));
        bottom.addChildren(console, promptRow);

        var rightSide = new SplitView.Vertical().setPercentage(70).top(editorArea).bottom(bottom);
        rightSide.layout(l -> l.widthPercent(100).heightPercent(100));
        var main = new SplitView.Horizontal().setPercentage(18).left(left).right(rightSide);
        main.layout(l -> l.widthPercent(100).flex(1));
        root.addChildren(toolbar, main);

        // Capture phase: the code editor would otherwise take Ctrl+S as text input.
        root.addEventListener(UIEvents.KEY_DOWN, this::onKey, true);
        tabs.setOnTabSelected(tab -> highlightCurrentFile());
        updateEmptyState();
    }

    private Button button(String text, String tooltip, Runnable action) {
        Button b = new Button();
        b.setText(Component.literal(text));
        b.layout(l -> l.height(14).paddingHorizontal(3));
        b.style(s -> s.tooltips(Component.literal(tooltip)));
        b.setOnClick(e -> action.run());
        return b;
    }

    private void onKey(UIEvent e) {
        boolean ctrl = (e.modifiers & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0 || e.isCtrlDown();
        if (e.keyCode == GLFW.GLFW_KEY_S && ctrl) {
            ifOpen(this::save);
            e.stopPropagation();
        } else if (e.keyCode == GLFW.GLFW_KEY_F5) {
            ifOpen(this::checkSyntax);
            e.stopPropagation();
        }
    }

    // ---- Files -----------------------------------------------------------------------------------------------

    private List<Path> listFiles() {
        List<Path> found = new ArrayList<>();
        if (Files.isDirectory(cartridgeDir)) {
            try (Stream<Path> stream = Files.walk(cartridgeDir, 3)) {
                stream.filter(Files::isRegularFile)
                        .filter(p -> !p.getFileName().toString().equals("metadata.json"))
                        .sorted((a, b) -> relative(a).compareToIgnoreCase(relative(b)))
                        .forEach(found::add);
            } catch (IOException e) {
                log("ERROR", "Could not read the file list: " + e.getMessage(), ERROR);
            }
        }
        return found;
    }

    private void refreshFiles() {
        files.clear();
        files.addAll(listFiles());
        fileList.clearAllScrollViewChildren();
        for (Path file : files) {
            Label item = new Label();
            boolean text = isText(file);
            item.textStyle(s -> s.textColor(text ? TEXT : DIM).adaptiveHeight(true));
            item.setValue(Component.literal(relative(file)));
            item.layout(l -> l.widthPercent(100).paddingAll(1));
            item.style(s -> s.tooltips(Component.literal(text ? "Open" : "Not a text file: use it from Lua")));
            item.addEventListener(UIEvents.MOUSE_DOWN, e -> {
                if (text) open(file);
            });
            fileList.addScrollViewChild(item);
        }
        highlightCurrentFile();
    }

    private void highlightCurrentFile() {
        OpenFile current = current();
        var children = fileList.getContentHost().getChildren();
        for (int i = 0; i < children.size() && i < files.size(); i++) {
            boolean selected = current != null && files.get(i).equals(current.path);
            children.get(i).style(s -> s.background(selected ? new ColorRectTexture(SELECTED) : new ColorRectTexture(0)));
        }
    }

    private String relative(Path file) {
        return cartridgeDir.relativize(file).toString().replace('\\', '/');
    }

    private static boolean isText(Path file) {
        String name = file.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot > 0 && TEXT_EXTENSIONS.contains(name.substring(dot + 1).toLowerCase(Locale.ROOT));
    }

    private void open(Path path) {
        for (OpenFile f : openFiles) {
            if (f.path.equals(path)) {
                tabs.selectTab(f.tab);
                return;
            }
        }
        String content;
        try {
            if (Files.exists(path) && Files.size(path) > MAX_EDITABLE_BYTES) {
                log("WARN", relative(path) + " is over 1 MiB: edit it outside the game.", WARN);
                return;
            }
            content = Files.exists(path) ? Files.readString(path) : "";
        } catch (IOException e) {
            log("ERROR", "Could not open " + relative(path) + ": " + e.getMessage(), ERROR);
            return;
        }
        OpenFile file = new OpenFile(path, content);
        if (path.getFileName().toString().endsWith(".lua")) file.editor.setLanguage(LuaLanguage.INSTANCE);
        file.editor.setValue(file.saved.split("\n", -1), false);
        file.editor.layout(l -> l.widthPercent(100).heightPercent(100));
        file.editor.setLinesResponder(lines -> updateTitle(file));
        updateTitle(file);
        UIElement content2 = new UIElement().layout(l -> l.widthPercent(100).heightPercent(100));
        content2.addChild(file.editor);
        openFiles.add(file);
        tabs.addTab(file.tab, content2);
        tabs.selectTab(file.tab);
        updateEmptyState();
        highlightCurrentFile();
    }

    private void updateTitle(OpenFile file) {
        file.tab.setText(Component.literal(file.path.getFileName() + (file.dirty() ? " *" : "")));
    }

    private void updateEmptyState() {
        boolean none = openFiles.isEmpty();
        noFileOpen.setDisplay(none);
        tabs.setDisplay(!none);
    }

    @Nullable
    private OpenFile current() {
        Tab selected = tabs.getSelectedTab();
        for (OpenFile f : openFiles) {
            if (f.tab == selected) return f;
        }
        return null;
    }

    private void ifOpen(java.util.function.Consumer<OpenFile> action) {
        OpenFile file = current();
        if (file == null) {
            log("WARN", "No file open.", WARN);
        } else {
            action.accept(file);
        }
    }

    private boolean write(OpenFile file) {
        String text = file.text();
        try {
            Files.createDirectories(file.path.getParent());
            Files.writeString(file.path, file.crlf ? text.replace("\n", "\r\n") : text);
            file.saved = text;
            updateTitle(file);
            return true;
        } catch (IOException e) {
            log("ERROR", "Could not save " + relative(file.path) + ": " + e.getMessage(), ERROR);
            return false;
        }
    }

    private void save(OpenFile file) {
        if (write(file)) {
            savedAt = Util.getMillis();
            log("INFO", "Saved " + relative(file.path), OK);
        }
    }

    private void saveAll() {
        int count = 0;
        for (OpenFile file : openFiles) {
            if (file.dirty() && write(file)) count++;
        }
        savedAt = Util.getMillis();
        log("INFO", count == 0 ? "Nothing to save." : "Saved " + count + (count == 1 ? " file." : " files."), OK);
    }

    private void closeCurrent() {
        OpenFile file = current();
        if (file == null) return;
        if (file.dirty() && !write(file)) return;
        openFiles.remove(file);
        tabs.removeTab(file.tab);
        if (!openFiles.isEmpty()) tabs.selectTab(openFiles.getLast().tab);
        updateEmptyState();
        highlightCurrentFile();
    }

    private void askNewScript() {
        Dialog.stringEditorDialog("New Lua script", "script.lua", null, this::createScript).show(root);
    }

    private void createScript(String name) {
        String clean = name.trim().replace('\\', '/');
        if (!SCRIPT_NAME.matcher(clean).matches()) {
            log("WARN", "Not a script name: " + name + " (letters, digits, - and _, with / between folders)", WARN);
            return;
        }
        if (!clean.endsWith(".lua")) clean += ".lua";
        Path target = cartridgeDir.resolve(clean).normalize();
        if (!target.startsWith(cartridgeDir.normalize())) return;
        if (Files.exists(target)) {
            log("WARN", clean + " already exists.", WARN);
            open(target);
            return;
        }
        try {
            Files.createDirectories(target.getParent());
            Files.writeString(target, NEW_SCRIPT);
            log("INFO", "Created " + clean, OK);
            refreshFiles();
            open(target);
        } catch (IOException e) {
            log("ERROR", "Could not create " + clean + ": " + e.getMessage(), ERROR);
        }
    }

    private void askDelete() {
        OpenFile file = current();
        if (file == null) {
            log("WARN", "Open the file to delete first.", WARN);
            return;
        }
        Dialog.showCheckBox("Delete file", Component.literal("Delete " + relative(file.path) + " from disk? This can't be undone."),
                yes -> {
                    if (yes) delete(file);
                }).show(root);
    }

    private void delete(OpenFile file) {
        try {
            Files.deleteIfExists(file.path);
            openFiles.remove(file);
            tabs.removeTab(file.tab);
            if (!openFiles.isEmpty()) tabs.selectTab(openFiles.getLast().tab);
            log("INFO", "Deleted " + relative(file.path), WARN);
            updateEmptyState();
            refreshFiles();
        } catch (IOException e) {
            log("ERROR", "Could not delete " + relative(file.path) + ": " + e.getMessage(), ERROR);
        }
    }

    @Override
    public void onFilesDrop(List<Path> dropped) {
        CartridgeManager.importFiles(cartridgeId, dropped);
        log("INFO", "Copied " + dropped.size() + (dropped.size() == 1 ? " file" : " files") + " into the cartridge.", OK);
        refreshFiles();
    }

    // ---- Properties ------------------------------------------------------------------------------------------

    private void showProperties() {
        CartridgeMetadata meta = CartridgeManager.getMetadata(cartridgeId);
        TextField title = new TextField().setText(nonNull(meta.title, cartridgeId), false);
        TextField author = new TextField().setText(nonNull(meta.author, ""), false);
        TextField version = new TextField().setText(nonNull(meta.version, "1.0.0"), false);
        TextArea description = new TextArea().setValue(nonNull(meta.description, "").split("\n", -1), false);
        description.layout(l -> l.widthPercent(100).height(60));
        Dialog dialog = new Dialog();
        dialog.setTitle("Cartridge properties");
        dialog.addContent(field("Title", title));
        dialog.addContent(field("Author", author));
        dialog.addContent(field("Version", version));
        dialog.addContent(field("Description", description));
        dialog.addButton(new Button().setText(Component.literal("Save")).setOnClick(e -> {
            meta.title = title.getText().trim();
            meta.author = author.getText().trim();
            meta.version = version.getText().trim();
            meta.description = String.join("\n", description.getValue()).trim();
            CartridgeManager.saveMetadata(cartridgeId, meta);
            savedAt = Util.getMillis();
            log("INFO", "Saved the cartridge properties.", OK);
            dialog.close();
        }));
        dialog.addButton(new Button().setText(Component.literal("Cancel")).setOnClick(e -> dialog.close()));
        dialog.show(root);
    }

    private static UIElement field(String name, UIElement input) {
        Label label = new Label();
        label.textStyle(s -> s.adaptiveHeight(true).textColor(DIM));
        label.setValue(Component.literal(name));
        if (!(input instanceof TextArea)) input.layout(l -> l.widthPercent(100).height(14));
        return new UIElement().layout(l -> l.widthPercent(100).gapAll(1)).addChildren(label, input);
    }

    private static String nonNull(@Nullable String value, String fallback) {
        return value != null ? value : fallback;
    }

    // ---- Lua -------------------------------------------------------------------------------------------------

    private void checkSyntax(OpenFile file) {
        try {
            LuaSandbox.createSandboxedGlobals().load(file.text(), "@" + relative(file.path));
            log("INFO", relative(file.path) + ": syntax OK.", OK);
        } catch (LuaError e) {
            log("ERROR", e.getMessage(), ERROR);
        }
    }

    private void runPrompt() {
        String code = prompt.getText().trim();
        if (code.isEmpty()) return;
        prompt.setText("", false);
        log("INPUT", "> " + code, TEXT);
        if (promptGlobals == null) {
            promptGlobals = LuaSandbox.createSandboxedGlobals();
            LuaSandbox.installTimeOnlyOs(promptGlobals);
            FolderRequire.install(promptGlobals, cartridgeDir, cartridgeDir.resolve("assets"));
        }
        try {
            LuaValue chunk;
            try {
                chunk = promptGlobals.load("return " + code, "=prompt");
            } catch (LuaError notAnExpression) {
                chunk = promptGlobals.load(code, "=prompt");
            }
            LuaValue result = chunk.call();
            log("RESULT", "= " + (result.isnil() ? "nil" : result.tojstring()), RESULT);
        } catch (LuaError e) {
            log("ERROR", e.getMessage(), ERROR);
        } catch (RuntimeException e) {
            log("ERROR", String.valueOf(e), ERROR);
        }
    }

    // ---- Console ---------------------------------------------------------------------------------------------

    private void log(String level, String message, int color) {
        String time = new SimpleDateFormat("HH:mm:ss").format(new Date());
        Label line = new Label();
        line.textStyle(s -> s.textWrap(TextWrap.WRAP).adaptiveHeight(true).textColor(TEXT));
        line.layout(l -> l.widthPercent(100));
        line.setValue(Component.literal("[" + time + "] ").withStyle(ChatFormatting.DARK_GRAY)
                .append(Component.literal("[" + level + "] ").withColor(color & 0xFFFFFF))
                .append(Component.literal(message).withColor(TEXT & 0xFFFFFF)));
        var host = console.getContentHost();
        while (host.getChildren().size() >= MAX_LOG_LINES) {
            console.removeScrollViewChild(host.getChildren().getFirst());
        }
        console.addScrollViewChild(line);
        console.scrollToChildDelayed(line);
    }

    // ---- Screen ----------------------------------------------------------------------------------------------

    @Override
    public void tick() {
        super.tick();
        // Picks up files added or removed outside the game (say, in the cartridge folder).
        if (++ticks % 40 == 0 && !listFiles().equals(files)) refreshFiles();
        boolean show = Util.getMillis() - savedAt < 2500;
        if (show != showingSaved) {
            showingSaved = show;
            status.setValue(Component.literal(show ? "Saved to disk" : ""));
        }
    }

    /** Saves every changed file on any close (Esc, another screen opening, leaving the world). */
    @Override
    public void removed() {
        super.removed();
        for (OpenFile file : openFiles) {
            if (file.dirty()) write(file);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
