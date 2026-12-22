package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;

/** The ground a test alone in its batch starts on ({@link Alone}). */
final class AloneGameTests {

    /** How far beside the box the leftovers of this test are put: well within a village's reach of it. */
    private static final int BESIDE = 10;
    private static final int SETTLE_TICKS = 2;

    private AloneGameTests() {
    }

    /**
     * What earlier tests left round the box of a test alone in its batch is gone the moment it is
     * cleared (a bell, somebody standing about, a village in the book), and what is in its own box
     * is not touched. A test that shares its batch is not alone: what is round it is in use.
     */
    static void aTestAloneInItsBatchStartsOnClearGround(GameTestHelper helper) {
        var level = helper.getLevel();
        var own = helper.getBounds();
        helper.assertTrue(Alone.inItsBatch(helper, "a_test_alone_in_its_batch_starts_on_clear_ground"), "this test has a batch of its own");
        helper.assertTrue(!Alone.inItsBatch(helper, "runtime_answers_debug_command"), "a test of the common batch is not alone");
        helper.assertTrue(!Alone.inItsBatch(helper, "at_night_a_gatherer_goes_home_to_a_bed_through_the_door"),
                "nor is one of two that share a batch");
        helper.assertTrue(!Alone.inItsBatch(helper, "no_such_test"), "nor one nobody knows");

        var beside = BlockPos.containing(own.maxX + BESIDE, own.minY + 1, own.getCenter().z);
        var within = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(beside, Blocks.BELL.defaultBlockState());
        level.setBlockAndUpdate(within, Blocks.BELL.defaultBlockState());
        var stray = EntityType.PIG.create(level, EntitySpawnReason.COMMAND);
        stray.snapTo(beside.getX() + 0.5, beside.getY() + 1, beside.getZ() + 0.5);
        stray.setNoGravity(true);
        level.addFreshEntity(stray);
        var mine = helper.spawnWithNoFreeWill(EntityType.PIG, 1, 2, 1);
        mine.setNoGravity(true);
        var left = Village.found(new VillageId(UUID.randomUUID()), VillageSite.at(SettlementScanner.position(beside), Landscape.PLAINS),
                "Deixada", level.getSeed(), level.getGameTime());
        villages(helper).save(left);

        // The bells are points of interest a tick or two after they are set; the clearing is done at once.
        helper.runAfterDelay(SETTLE_TICKS, () -> {
            helper.assertTrue(level.getPoiManager().getType(beside).isPresent() && level.getPoiManager().getType(within).isPresent(),
                    "both bells should be points of interest before the clearing");
            Alone.clear(helper);
            boolean bellGone = level.getBlockState(beside).isAir() && level.getPoiManager().getType(beside).isEmpty();
            boolean strayGone = stray.isRemoved();
            boolean villageGone = villages(helper).find(left.id()).isEmpty();
            boolean ownBell = level.getBlockState(within).is(Blocks.BELL) && level.getPoiManager().getType(within).isPresent();
            boolean ownPig = mine.isAlive();
            level.setBlockAndUpdate(beside, Blocks.AIR.defaultBlockState());
            stray.discard();
            mine.discard();
            villages(helper).remove(left.id());
            helper.assertTrue(bellGone, "the bell an earlier test left beside the box should be gone, and its point of interest with it");
            helper.assertTrue(strayGone, "whoever an earlier test left standing beside the box should be gone");
            helper.assertTrue(villageGone, "a village an earlier test left in the book should be gone");
            helper.assertTrue(ownBell, "the test's own bell, inside its box, stays a point of interest");
            helper.assertTrue(ownPig, "whoever is in the test's own box stays");
            helper.succeed();
        });
    }
}
