package dev.devce.rocketnautics.content.sputnik.graph.node;

import com.lowdragmc.kilagraph.graph.core.AnnotatedNode;
import com.lowdragmc.kilagraph.graph.exec.EvalContext;
import dev.devce.rocketnautics.api.peripherals.IPeripheral;
import dev.devce.rocketnautics.api.peripherals.PeripheralRegistry;
import dev.devce.rocketnautics.content.blocks.SputnikBlockEntity;
import dev.devce.rocketnautics.content.sputnik.graph.ProbeEnvironment;
import dev.devce.rocketnautics.content.sputnik.graph.ProbeValues;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.function.Function;

/**
 * Drives one peripheral (an engine, a gyrodyne) by its ID, every probe tick, like the ImGui editor's actuators. An ID
 * below 0, or one no peripheral in the probe's dimension has, does nothing. Its outputs read the peripheral back: the
 * editor shows them as they were right after this tick's write, and nodes wired to them read the peripheral directly.
 * Each subclass declares its {@code int id} input port itself, as its first field, so ID is the node's top port.
 */
public abstract class ProbeActuatorNode extends AnnotatedNode implements ProbeOutputNode {

    @Override
    public final void evaluate(EvalContext ctx) {
        SputnikBlockEntity probe = ProbeEnvironment.probeOf(ctx);
        IPeripheral peripheral = probe == null ? null : find(probe, ctx.getInt("id", -1));
        if (peripheral != null) readBack(peripheral, ctx::setOutput);
        else readDefaults(ctx::setOutput);
    }

    @Override
    public final void output(SputnikBlockEntity probe, Function<String, Object> inputs, Map<String, String> shownInEditor) {
        Integer id = EvalContext.coerce(inputs.apply("id"), Integer.class);
        IPeripheral peripheral = id == null ? null : find(probe, id);
        if (peripheral == null) return;
        write(peripheral, inputs);
        readBack(peripheral, (port, value) -> shownInEditor.put(port, ProbeValues.format(value)));
    }

    /** Sends this tick's inputs to the peripheral. */
    protected abstract void write(IPeripheral peripheral, Function<String, Object> inputs);

    /** Reports what the peripheral says now, by output port id. */
    protected abstract void readBack(IPeripheral peripheral, Output out);

    /** The outputs with no peripheral. */
    protected abstract void readDefaults(Output out);

    @Override
    public boolean isThreadSafe() {
        return false;
    }

    @Nullable
    private static IPeripheral find(SputnikBlockEntity probe, int id) {
        if (id < 0 || probe.getLevel() == null) return null;
        var peripheral = PeripheralRegistry.getPeripheralById(probe.getLevel(), id);
        return peripheral == null || peripheral.isRemoved() ? null : peripheral;
    }

    protected static double number(Function<String, Object> inputs, String id, double fallback) {
        Double value = EvalContext.coerce(inputs.apply(id), Double.class);
        return value == null || value.isNaN() ? fallback : value;
    }

    protected static boolean bool(Function<String, Object> inputs, String id, boolean fallback) {
        return inputs.apply(id) instanceof Boolean b ? b : fallback;
    }

    @FunctionalInterface
    protected interface Output {
        void set(String port, Object value);
    }
}
