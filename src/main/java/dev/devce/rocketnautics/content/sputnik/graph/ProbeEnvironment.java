package dev.devce.rocketnautics.content.sputnik.graph;

import com.lowdragmc.kilagraph.graph.exec.EvalContext;
import com.lowdragmc.kilagraph.graph.exec.EvaluationEnvironment;
import com.lowdragmc.kilagraph.graph.exec.ExecContext;
import com.lowdragmc.kilagraph.graph.exec.VariableStore;
import dev.devce.rocketnautics.content.blocks.SputnikBlockEntity;
import org.jetbrains.annotations.Nullable;

import java.util.OptionalLong;

/** A probe graph's run environment: KilaGraph's variables plus the probe the graph runs on. */
public class ProbeEnvironment extends EvaluationEnvironment {

    private final SputnikBlockEntity probe;

    public ProbeEnvironment(SputnikBlockEntity probe) {
        this(probe, new VariableStore());
    }

    private ProbeEnvironment(SputnikBlockEntity probe, VariableStore variables) {
        super(variables, OptionalLong.empty());
        this.probe = probe;
    }

    public SputnikBlockEntity probe() {
        return probe;
    }

    /** Subgraphs get their own variables but run on the same probe. */
    @Override
    public EvaluationEnvironment createChild(VariableStore childVariables) {
        return new ProbeEnvironment(probe, childVariables);
    }

    /** The probe a node runs on, or null when the graph runs without one (in a test, say). */
    @Nullable
    public static SputnikBlockEntity probeOf(EvalContext ctx) {
        return ctx.getExecutor().getEnvironment() instanceof ProbeEnvironment env ? env.probe : null;
    }

    @Nullable
    public static SputnikBlockEntity probeOf(ExecContext ctx) {
        return ctx.getExecutor().getEnvironment() instanceof ProbeEnvironment env ? env.probe : null;
    }
}
