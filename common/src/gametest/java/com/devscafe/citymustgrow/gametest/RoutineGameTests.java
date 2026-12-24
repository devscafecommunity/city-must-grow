package com.devscafe.citymustgrow.gametest;

import com.devscafe.citymustgrow.common.profession.OwnProfession;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;

/**
 * One of the people's day ({@link com.devscafe.citymustgrow.common.actor.RoutineGoal}): a feedback
 * from the owner (2026-12-24) found a craftsman almost never at its workshop. The cause: one of the
 * people claims its workstation only within {@code Lodgings.REACH} of where it happens to stand,
 * which stayed at 48 blocks while the avenues made villages grow wider (decision
 * {@code forma-das-vilas} measured a level 6 capital's box diagonal up to 180 blocks after them) —
 * a smith living on one side of such a village could never reach its forge across it.
 */
final class RoutineGameTests {

    private RoutineGameTests() {
    }

    /**
     * One of the people, further from its workstation than the old reach allowed (but still well
     * short of a real village's diagonal), still finds and holds it: {@code Lodgings.REACH} covers
     * more than a corner of a village now.
     */
    static void aCraftsmanFarAcrossTheVillageStillHoldsItsWorkstation(GameTestHelper helper) {
        var bed = new BlockPos(5, 1, 5);
        var workstation = new BlockPos(42, 1, 42);
        double distance = Math.sqrt(workstation.distSqr(bed));
        helper.assertTrue(distance > 48, "past the old reach: " + distance);
        helper.setBlock(bed, Blocks.RED_BED.defaultBlockState().setValue(BedBlock.PART, BedPart.HEAD));
        helper.setBlock(workstation, OwnProfession.BAKER.block());
        var person = GameTestSupport.townsfolk(helper, bed.offset(1, 0, 0));
        long started = System.nanoTime();
        helper.succeedWhen(() -> {
            helper.assertTrue(person.jobSite().filter(helper.absolutePos(workstation)::equals).isPresent()
                            && person.getVillagerData().profession().is(OwnProfession.BAKER.professionKey()),
                    "past the old reach it still took the oven and the baker's trade: " + person.jobSite());
            long tookMillis = (System.nanoTime() - started) / 1_000_000;
            helper.assertTrue(tookMillis < 5_000, "found within a few game ticks, took " + tookMillis + " ms");
            person.discard();
            helper.setBlock(bed, Blocks.AIR);
            helper.setBlock(workstation, Blocks.AIR);
        });
    }
}
