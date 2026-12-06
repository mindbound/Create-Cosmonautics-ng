package dev.devce.rocketnautics.gametest;

import dev.devce.rocketnautics.RocketNautics;
import dev.devce.rocketnautics.registry.RocketBlocks;
import dev.devce.rocketnautics.registry.RocketTags;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * Data that only datagen writes (src/generated): blocks that drop themselves, the Drain Valve's recipe, Sable's
 * light tag. Upstream added blocks without running datagen, so the MFD, the Drain Valve and the Sputnik Link had no
 * loot table (they dropped nothing) and the Drain Valve no recipe. Drops are read from the loot table; nothing is
 * dropped in the world (an item entity crashes the test server).
 */
@GameTestHolder(RocketNautics.MODID)
@PrefixGameTestTemplate(false)
public final class GeneratedDataGameTests {

    private GeneratedDataGameTests() {}

    @GameTest(template = "empty")
    public static void newerBlocksDropThemselves(GameTestHelper helper) {
        List<Block> blocks = List.of(RocketBlocks.MFD.get(), RocketBlocks.DRAIN_VALVE.get(), RocketBlocks.SPUTNIK_LINK.get());
        BlockPos pos = BlockPos.ZERO.above();
        for (Block block : blocks) {
            helper.setBlock(pos, block);
            BlockPos at = helper.absolutePos(pos);
            var drops = Block.getDrops(helper.getLevel().getBlockState(at), helper.getLevel(), at, helper.getLevel().getBlockEntity(at));
            helper.assertTrue(drops.size() == 1 && drops.get(0).is(block.asItem()),
                    block.getDescriptionId() + " should drop itself: " + drops);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void drainValveHasARecipe(GameTestHelper helper) {
        var recipe = helper.getLevel().getServer().getRecipeManager().byKey(RocketNautics.path("crafting/mechanisms/drain_valve"));
        helper.assertTrue(recipe.isPresent()
                        && recipe.get().value().getResultItem(helper.getLevel().registryAccess()).is(RocketBlocks.DRAIN_VALVE.get().asItem()),
                "the Drain Valve should have its crafting recipe");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void encasedRcsThrustersStayLight(GameTestHelper helper) {
        for (Block block : List.of(RocketBlocks.BRASS_ENCASED_RCS_THRUSTER.get(), RocketBlocks.COPPER_ENCASED_RCS_THRUSTER.get(),
                RocketBlocks.RAILWAY_ENCASED_RCS_THRUSTER.get(), RocketBlocks.RCS_THRUSTER.get())) {
            helper.assertTrue(block.defaultBlockState().is(RocketTags.BlockTags.LIGHT.tag), block.getDescriptionId() + " should be in sable:light");
        }
        helper.succeed();
    }
}
