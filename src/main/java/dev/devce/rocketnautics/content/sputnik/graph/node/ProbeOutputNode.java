package dev.devce.rocketnautics.content.sputnik.graph.node;

import dev.devce.rocketnautics.content.blocks.SputnikBlockEntity;

import java.util.Map;
import java.util.function.Function;

/**
 * A node that acts on the probe's surroundings: a display, later engines and links. It needs no exec wire:
 * the probe pulls its inputs every tick, after the graph's On Tick flows have run.
 */
public interface ProbeOutputNode {

    /**
     * @param inputs        reads one of this node's inputs, wired or not
     * @param shownInEditor the values to show next to this node's ports in the editor, by port id
     */
    void output(SputnikBlockEntity probe, Function<String, Object> inputs, Map<String, String> shownInEditor);
}
