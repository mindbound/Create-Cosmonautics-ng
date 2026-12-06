package dev.devce.rocketnautics.client.ui.probe;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.style.StylesheetManager;
import com.lowdragmc.lowdraglib2.nodegraphtookit.editor.GraphEditorView;
import com.mojang.logging.LogUtils;
import dev.devce.rocketnautics.content.sputnik.graph.ProbeGraph;
import dev.devce.rocketnautics.content.sputnik.graph.ProbeGraphRuntime;
import dev.devce.rocketnautics.content.sputnik.network.SputnikProbeSavePayload;
import dev.devce.rocketnautics.content.sputnik.network.SputnikRuntimeRequestPayload;
import dev.devce.rocketnautics.content.sputnik.network.SputnikRuntimeSnapshot;
import dev.devce.rocketnautics.content.sputnik.storage.SputnikStorageManager;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;

/**
 * The Sputnik probe's LDLib2 editor: KilaGraph's canvas on the probe's graph. Saves with the Save button, and
 * on any close when something changed. While open it asks the probe for its live values a few times a second.
 */
public class ProbeEditorScreen extends ModularUIScreen {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int LIVE_VALUE_INTERVAL_TICKS = 5;
    private static final int BACKGROUND = 0xFF1E2026;

    private final BlockPos pos;
    private final int sputnikId;
    private final GraphEditorView editor;
    private final Label status;
    private CompoundTag lastSaved;
    private int ticks;

    public static void open(BlockPos pos, int sputnikId, byte[] graphBytes) {
        var registries = Minecraft.getInstance().level != null
                ? Minecraft.getInstance().level.registryAccess() : null;
        ProbeGraph graph = null;
        if (graphBytes.length > 0 && registries != null) {
            try {
                graph = ProbeGraph.load(registries, SputnikStorageManager.decompressProbeGraph(graphBytes));
            } catch (Exception e) {
                LOGGER.error("Sputnik probe sp{}: could not read its graph; opening an empty one", sputnikId, e);
            }
        }
        Minecraft.getInstance().setScreen(new ProbeEditorScreen(pos, sputnikId, graph != null ? graph : new ProbeGraph()));
    }

    private ProbeEditorScreen(BlockPos pos, int sputnikId, ProbeGraph graph) {
        this(pos, sputnikId, graph, new UIElement(), new GraphEditorView(ProbeGraphView::new), new Label());
    }

    private ProbeEditorScreen(BlockPos pos, int sputnikId, ProbeGraph graph, UIElement root, GraphEditorView editor, Label status) {
        super(new ModularUI(UI.of(root, StylesheetManager.GDP)).shouldCloseOnKeyInventory(false),
                Component.literal("Sputnik probe"));
        this.pos = pos;
        this.sputnikId = sputnikId;
        this.editor = editor;
        this.status = status;

        // ModularUIScreen draws no background, and the canvas is see-through: without this the world (and chat)
        // shows behind the nodes.
        root.layout(l -> l.widthPercent(100).heightPercent(100));
        root.style(s -> s.background(new ColorRectTexture(BACKGROUND)));
        editor.layout(l -> l.widthPercent(100).heightPercent(100));
        root.addChild(editor);
        editor.loadGraph(graph, this::send);
        lastSaved = editor.serializeGraph();

        status.textStyle(s -> s.adaptiveWidth(true).textColor(0xFFE07070));
        editor.graphView.header.select(".__node-graph-view_header-right__").findFirst()
                .ifPresent(right -> right.addChild(status));
    }

    private void send(CompoundTag graph) {
        lastSaved = graph;
        PacketDistributor.sendToServer(new SputnikProbeSavePayload(pos, sputnikId, SputnikStorageManager.compressProbeGraph(graph)));
    }

    @Override
    public void tick() {
        super.tick();
        if (ticks++ % LIVE_VALUE_INTERVAL_TICKS == 0) {
            PacketDistributor.sendToServer(new SputnikRuntimeRequestPayload(pos, true));
        }
        var values = SputnikRuntimeSnapshot.getRawOnClient(pos);
        if (editor.getCurrentView() instanceof ProbeGraphView view) {
            view.applyLiveValues(values);
        }
        String error = values.contains(ProbeGraphRuntime.ERROR_KEY) ? values.getString(ProbeGraphRuntime.ERROR_KEY) : "";
        if (!error.equals(status.getValue() == null ? "" : status.getValue().getString())) {
            status.setValue(Component.literal(error));
        }
    }

    /** Saves on any close (Esc, another screen opening, disconnect) when the graph changed since the last save. */
    @Override
    public void removed() {
        super.removed();
        var current = editor.serializeGraph();
        if (!current.equals(lastSaved) && Minecraft.getInstance().getConnection() != null) {
            send(current);
        }
        SputnikRuntimeSnapshot.clearOnClient(pos);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
