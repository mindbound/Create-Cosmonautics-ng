package dev.devce.rocketnautics.content.sputnik.graph.node;

import com.lowdragmc.kilagraph.graph.core.AnnotatedNode;
import com.lowdragmc.kilagraph.graph.exec.EvalContext;
import dev.devce.rocketnautics.content.blocks.SputnikBlockEntity;
import dev.devce.rocketnautics.content.sputnik.graph.ProbeEnvironment;

/**
 * A node that reads the probe it runs on. With no probe (a graph run outside a probe) it outputs its defaults.
 * Not thread-safe: it reads block entity and ship state the game thread owns.
 */
public abstract class ProbeSensorNode extends AnnotatedNode {

    @Override
    public final void evaluate(EvalContext ctx) {
        SputnikBlockEntity probe = ProbeEnvironment.probeOf(ctx);
        if (probe != null) read(probe, ctx);
        else readDefaults(ctx);
    }

    protected abstract void read(SputnikBlockEntity probe, EvalContext ctx);

    protected abstract void readDefaults(EvalContext ctx);

    @Override
    public boolean isThreadSafe() {
        return false;
    }
}
