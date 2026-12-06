package dev.devce.rocketnautics.content.sputnik.node;

import dev.devce.rocketnautics.content.sputnik.model.SputnikNode;
import dev.devce.rocketnautics.content.sputnik.model.SputnikPin;

import java.util.List;

public interface INodeHandler {
    String getTypeId();
    String getTitle();
    String getCategory();
    int getHeaderColor();
    List<SputnikPin> createInputs();
    List<SputnikPin> createOutputs();
    void execute(SputnikNode node, NodeExecutionContext context);

    /**
     * Whether the editor may run this node on the client to preview it. Only nodes that compute from their own
     * settings and inputs (constants, math, logic, displays) qualify. Everything that reads the probe or the world,
     * or writes to anything, runs on the server only; the editor shows the values the server reports.
     */
    default boolean runsInEditor() {
        return false;
    }
}
