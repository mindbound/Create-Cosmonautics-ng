package dev.devce.rocketnautics.gametest;

import dev.devce.rocketnautics.RocketNautics;
import dev.devce.rocketnautics.content.blocks.SputnikBlockEntity;
import dev.devce.rocketnautics.content.sputnik.storage.SputnikStorageManager;
import dev.devce.rocketnautics.registry.RocketBlocks;
import dev.devce.rocketnautics.registry.RocketDataComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.devce.rocketnautics.gametest.ProbeGraphGameTests.altitudePlusOne;
import static dev.devce.rocketnautics.gametest.ProbeGraphGameTests.assertShowsAltitudePlusOne;

/**
 * A probe's program goes with it: the item a broken probe drops brings the program back where it is placed, and a
 * copy of a probe (its item placed while the probe is still there) gets its own ID with a copy of the program.
 * Items are taken from the loot table and placed the way a block item applies its components; nothing is dropped
 * in the world (an item entity crashes the test server).
 */
@GameTestHolder(RocketNautics.MODID)
@PrefixGameTestTemplate(false)
public final class ProbeKeepsProgramGameTests {

    private static final BlockPos FIRST = BlockPos.ZERO;
    private static final BlockPos SECOND = new BlockPos(2, 0, 0);

    private ProbeKeepsProgramGameTests() {}

    @GameTest(template = "empty")
    public static void brokenProbeKeepsItsProgram(GameTestHelper helper) {
        int id = probeWithProgram(helper, FIRST, "kept");
        helper.startSequence()
                .thenExecuteAfter(2, () -> {
                    ItemStack item = dropOf(helper, FIRST);
                    helper.assertTrue(Integer.valueOf(id).equals(item.get(RocketDataComponents.SPUTNIK_ID)),
                            "the dropped probe should carry ID " + id + ", has " + item.get(RocketDataComponents.SPUTNIK_ID));
                    helper.setBlock(FIRST, Blocks.AIR);
                    place(helper, SECOND, item);
                })
                .thenWaitUntil(() -> {
                    var probe = (SputnikBlockEntity) helper.getBlockEntity(SECOND);
                    helper.assertTrue(probe.getSputnikId() == id, "the placed probe should keep ID " + id + ", has " + probe.getSputnikId());
                    assertShowsAltitudePlusOne(helper, probe, "kept");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty")
    public static void copiedProbeGetsItsOwnIdAndProgram(GameTestHelper helper) {
        int id = probeWithProgram(helper, FIRST, "copied");
        helper.startSequence()
                .thenExecuteAfter(2, () -> place(helper, SECOND, dropOf(helper, FIRST)))
                .thenWaitUntil(() -> {
                    var original = (SputnikBlockEntity) helper.getBlockEntity(FIRST);
                    var copy = (SputnikBlockEntity) helper.getBlockEntity(SECOND);
                    helper.assertTrue(original.getSputnikId() == id, "the original should keep ID " + id + ", has " + original.getSputnikId());
                    helper.assertTrue(copy.getSputnikId() > 0 && copy.getSputnikId() != id,
                            "the copy should get an ID of its own, has " + copy.getSputnikId());
                    helper.assertTrue(SputnikStorageManager.loadProbeGraph(helper.getLevel().getServer(), copy.getSputnikId()) != null,
                            "the copy's program should be saved under its own ID");
                    assertShowsAltitudePlusOne(helper, copy, "copied");
                    assertShowsAltitudePlusOne(helper, original, "copied");
                })
                .thenSucceed();
    }

    /** A probe with a saved Altitude + 1 program; returns its ID. */
    private static int probeWithProgram(GameTestHelper helper, BlockPos pos, String label) {
        var server = helper.getLevel().getServer();
        int id = SputnikStorageManager.allocateId(server);
        SputnikStorageManager.saveProbeGraph(server, id, altitudePlusOne(label).save(helper.getLevel().registryAccess()));
        helper.setBlock(pos, RocketBlocks.SPUTNIK.get());
        ((SputnikBlockEntity) helper.getBlockEntity(pos)).setSputnikId(id);
        return id;
    }

    /** What the probe at pos would drop when broken. */
    private static ItemStack dropOf(GameTestHelper helper, BlockPos pos) {
        BlockPos at = helper.absolutePos(pos);
        var drops = Block.getDrops(helper.getLevel().getBlockState(at), helper.getLevel(), at, helper.getLevel().getBlockEntity(at));
        helper.assertTrue(drops.size() == 1 && drops.get(0).is(RocketBlocks.SPUTNIK.get().asItem()), "a probe should drop itself: " + drops);
        return drops.get(0);
    }

    /** Places a probe item as a block item does: the block, then the item's components on its block entity. */
    private static void place(GameTestHelper helper, BlockPos pos, ItemStack item) {
        helper.setBlock(pos, RocketBlocks.SPUTNIK.get());
        helper.getBlockEntity(pos).applyComponentsFromItemStack(item);
    }
}
