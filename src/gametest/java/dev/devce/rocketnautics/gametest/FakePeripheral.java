package dev.devce.rocketnautics.gametest;

import dev.devce.rocketnautics.api.peripherals.IPeripheral;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** An engine or gyrodyne for tests: remembers what it was told and answers what it is set to answer. */
final class FakePeripheral implements IPeripheral {

    final Map<String, double[]> written = new HashMap<>();
    final Map<String, Double> answers = new HashMap<>();
    private final Level level;
    private final int id;
    private final UUID uuid = UUID.randomUUID();

    FakePeripheral(Level level, int id) {
        this.level = level;
        this.id = id;
    }

    double last(String key) {
        double[] values = written.get(key);
        return values == null ? Double.NaN : values[0];
    }

    @Override public String getPeripheralType() { return "test"; }
    @Override public BlockPos getBlockPos() { return BlockPos.ZERO; }
    @Override public Level getLevel() { return level; }
    @Override public boolean isRemoved() { return false; }
    @Override public UUID getUniqueId() { return uuid; }
    @Override public int getPeripheralId() { return id; }
    @Override public double readValue(String key) { return answers.getOrDefault(key, 0.0); }
    @Override public void writeValue(String key, double value) { written.put(key, new double[]{value}); }
    @Override public void writeValues(String key, double... values) { written.put(key, values.clone()); }
}
