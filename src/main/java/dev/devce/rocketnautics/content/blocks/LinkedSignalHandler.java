package dev.devce.rocketnautics.content.blocks;

import java.util.HashMap;
import java.util.Map;
import java.util.Iterator;

import com.simibubi.create.Create;
import com.simibubi.create.content.redstone.link.IRedstoneLinkable;
import com.simibubi.create.content.redstone.link.RedstoneLinkNetworkHandler.Frequency;
import com.simibubi.create.infrastructure.config.AllConfigs;

import net.createmod.catnip.data.Couple;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.joml.Vector3d;

/**
 * Real Bridge to Create's Wireless Redstone Network.
 * Improved with automatic cleanup for ghost signals and Sable coordinates projection.
 */
public class LinkedSignalHandler {

    private static final Map<Level, Map<LinkKey, VirtualLink>> links = new HashMap<>();
    private static long tickCounter = 0;

    public static void setSignal(Level level, ItemStack s1, ItemStack s2, BlockPos pos, double strength) {
        if (level.isClientSide) return;
        
        LinkKey key = new LinkKey(Couple.create(Frequency.of(s1), Frequency.of(s2)), pos, true);
        Map<LinkKey, VirtualLink> worldLinks = links.computeIfAbsent(level, k -> new HashMap<>());
        
        VirtualLink link = worldLinks.computeIfAbsent(key, k -> {
            VirtualLink newLink = new VirtualLink(level, key.couple, pos, true);
            Create.REDSTONE_LINK_NETWORK_HANDLER.addToNetwork(level, newLink);
            return newLink;
        });
        
        link.currentStrength = (int) Math.max(0, Math.min(15, strength));
        link.lastUpdateTick = tickCounter;
        Create.REDSTONE_LINK_NETWORK_HANDLER.updateNetworkOf(level, link);
    }

    public static double getSignal(Level level, ItemStack s1, ItemStack s2, BlockPos pos) {
        if (level.isClientSide) return 0;
        
        LinkKey key = new LinkKey(Couple.create(Frequency.of(s1), Frequency.of(s2)), pos, false);
        Map<LinkKey, VirtualLink> worldLinks = links.computeIfAbsent(level, k -> new HashMap<>());
        
        VirtualLink link = worldLinks.computeIfAbsent(key, k -> {
            VirtualLink newLink = new VirtualLink(level, key.couple, pos, false);
            Create.REDSTONE_LINK_NETWORK_HANDLER.addToNetwork(level, newLink);
            return newLink;
        });
        
        link.lastUpdateTick = tickCounter;
        link.receivedStrength = strongestInRange(level, link);
        return link.receivedStrength;
    }

    /**
     * Create sets a listener's strength only when a transmitter on its frequency changes, so a receiver added next to a
     * steady transmitter, or one that moves on a ship, would keep a stale value. Read the network directly instead,
     * with Create's link range between world positions (a link on a ship counts where the ship is, as Sable does).
     */
    private static int strongestInRange(Level level, VirtualLink receiver) {
        double range = AllConfigs.server().logistics.linkRange.get();
        Vector3d at = worldCenter(level, receiver.getLocation());
        int power = 0;
        for (IRedstoneLinkable other : Create.REDSTONE_LINK_NETWORK_HANDLER.getNetworkOf(level, receiver)) {
            if (other == receiver || other.isListening() || !other.isAlive()) continue;
            if (worldCenter(level, other.getLocation()).distanceSquared(at) >= range * range) continue;
            power = Math.max(power, other.getTransmittedStrength());
            if (power >= 15) break;
        }
        return power;
    }

    private static Vector3d worldCenter(Level level, BlockPos pos) {
        Vector3d center = new Vector3d(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        dev.ryanhcode.sable.sublevel.SubLevel subLevel = dev.ryanhcode.sable.Sable.HELPER.getContaining(level, pos);
        if (subLevel != null) subLevel.logicalPose().transformPosition(center);
        return center;
    }

    public static void tick(Level level) {
        if (level.isClientSide) return;
        tickCounter++;
        
        Map<LinkKey, VirtualLink> worldLinks = links.get(level);
        if (worldLinks == null) return;
        
        Iterator<Map.Entry<LinkKey, VirtualLink>> it = worldLinks.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<LinkKey, VirtualLink> entry = it.next();
            VirtualLink link = entry.getValue();
            
            // If the link hasn't been updated for 10 ticks, it's considered dead
            if (tickCounter - link.lastUpdateTick > 10) {
                Create.REDSTONE_LINK_NETWORK_HANDLER.removeFromNetwork(level, link);
                it.remove();
            }
        }
    }

    public static void onWorldUnload(Level level) {
        links.remove(level);
    }

    private record LinkKey(Couple<Frequency> couple, BlockPos pos, boolean isTransmitter) {}

    private static class VirtualLink implements IRedstoneLinkable {
        private final Level level;
        private final Couple<Frequency> key;
        private final BlockPos pos;
        private final boolean isTransmitter;
        
        long lastUpdateTick = 0;
        int currentStrength = 0;
        int receivedStrength = 0;

        public VirtualLink(Level level, Couple<Frequency> key, BlockPos pos, boolean isTransmitter) {
            this.level = level;
            this.key = key;
            this.pos = pos;
            this.isTransmitter = isTransmitter;
        }

        @Override
        public int getTransmittedStrength() {
            return isTransmitter ? currentStrength : 0;
        }

        @Override
        public void setReceivedStrength(int power) {
            this.receivedStrength = power;
        }

        @Override
        public boolean isListening() {
            return !isTransmitter;
        }

        @Override
        public boolean isAlive() {
            return true;
        }

        @Override
        public Couple<Frequency> getNetworkKey() {
            return key;
        }

        @Override
        public BlockPos getLocation() {
            // Project the block coordinates to actual world coordinates if inside a moving Sable sublevel.
            // This prevents Create from calculating 20M+ block distance attenuation.
            if (level != null) {
                dev.ryanhcode.sable.sublevel.SubLevel subLevel = dev.ryanhcode.sable.Sable.HELPER.getContaining(level, pos);
                if (subLevel != null) {
                    org.joml.Vector3d realPos = new org.joml.Vector3d(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
                    subLevel.logicalPose().transformPosition(realPos);
                    return BlockPos.containing(realPos.x, realPos.y, realPos.z);
                }
            }
            return pos;
        }
    }
}
