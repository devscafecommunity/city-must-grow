package com.devscafe.citymustgrow.gametest;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.work.LevelFields;
import com.devscafe.citymustgrow.common.work.LevelForest;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.devscafe.citymustgrow.core.work.FarmZone;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The village's fields and woods: watered bare farmland is sown, sugar cane is cut and grows back
 * (R1.11); a 2x2 tree is replanted as a square and mangroves are left alone (R1.8).
 */
final class FieldsGameTests {

    private FieldsGameTests() {
    }

    static void wateredFarmlandIsSownAndSugarCaneCut(GameTestHelper helper) {
        ground(helper);
        var level = helper.getLevel();
        var village = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(at(helper, 0, 1, 0), Landscape.PLAINS), "Searas", level.getSeed(), level.getGameTime());
        var fields = new LevelFields(level, crop -> FarmZone.contains(village, crop));
        helper.setBlock(new BlockPos(3, 0, 3), Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, FarmBlock.MAX_MOISTURE));
        helper.setBlock(new BlockPos(5, 0, 3), Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 0));
        helper.setBlock(new BlockPos(8, 0, 4), Blocks.WATER);
        for (int y = 1; y <= 3; y++) {
            helper.setBlock(new BlockPos(8, y, 5), Blocks.SUGAR_CANE);
        }
        helper.setBlock(new BlockPos(4, 0, 8), Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, FarmBlock.MAX_MOISTURE));
        helper.setBlock(new BlockPos(4, 1, 8), ((CropBlock) Blocks.WHEAT).getStateForAge(CropBlock.MAX_AGE));
        var around = at(helper, 4, 1, 4);

        var bare = fields.bareFarmlandNear(around, 16).filter(land -> inside(helper, land)).toList();
        helper.assertTrue(bare.equals(java.util.List.of(at(helper, 3, 1, 3))), "only watered bare farmland is sown: " + bare);
        helper.assertTrue(!fields.sow(at(helper, 5, 1, 3), ResourceId.parse("wheat_seeds")), "dry farmland is not sown");
        helper.assertTrue(fields.sow(at(helper, 3, 1, 3), ResourceId.parse("carrot")), "watered farmland is sown");
        helper.assertBlockPresent(Blocks.CARROTS, new BlockPos(3, 1, 3));

        var cane = at(helper, 8, 2, 5);
        helper.assertTrue(fields.ripeCropsNear(around, 16).anyMatch(cane::equals), "a cane two tall is ripe");
        var cut = fields.harvest(cane);
        helper.assertTrue(cut.equals(java.util.Map.of(ResourceId.parse("sugar_cane"), 2)), "two cane cut: " + cut);
        helper.assertBlockPresent(Blocks.SUGAR_CANE, new BlockPos(8, 1, 5));
        helper.assertBlockNotPresent(Blocks.SUGAR_CANE, new BlockPos(8, 2, 5));

        var wheat = fields.harvest(at(helper, 4, 1, 8));
        helper.assertTrue(wheat.getOrDefault(ResourceId.parse("wheat"), 0) == 1, "the wheat is harvested: " + wheat);
        helper.assertTrue(helper.getBlockState(new BlockPos(4, 1, 8)).getValue(CropBlock.AGE) == 0, "and replanted");
        helper.succeed();
    }

    static void aSquareTreeIsReplantedAsASquareAndMangrovesAreLeftAlone(GameTestHelper helper) {
        ground(helper);
        var forest = new LevelForest(helper.getLevel());
        for (int y = 1; y <= 4; y++) {
            for (var foot : java.util.List.of(new BlockPos(6, y, 6), new BlockPos(7, y, 6), new BlockPos(6, y, 7), new BlockPos(7, y, 7))) {
                helper.setBlock(foot, Blocks.DARK_OAK_LOG);
            }
        }
        var darkLeaves = wild(Blocks.DARK_OAK_LEAVES.defaultBlockState());
        for (int x = 5; x <= 8; x++) {
            for (int z = 5; z <= 8; z++) {
                helper.setBlock(new BlockPos(x, 5, z), darkLeaves);
            }
        }
        for (int y = 1; y <= 3; y++) {
            helper.setBlock(new BlockPos(13, y, 8), Blocks.MANGROVE_LOG);
        }
        helper.setBlock(new BlockPos(13, 4, 8), wild(Blocks.MANGROVE_LEAVES.defaultBlockState()));

        var trees = forest.treesNear(at(helper, 6, 1, 6), 16).filter(tree -> inside(helper, tree.base())).toList();
        helper.assertTrue(trees.size() == 1, "one dark oak, no mangrove: " + trees);
        var oak = trees.getFirst();
        helper.assertTrue(oak.logs().size() == 16, "the whole square trunk is one tree: " + oak.logs().size());
        oak.logs().forEach(forest::fell);
        forest.replant(oak);
        for (var foot : java.util.List.of(new BlockPos(6, 1, 6), new BlockPos(7, 1, 6), new BlockPos(6, 1, 7), new BlockPos(7, 1, 7))) {
            helper.assertBlockPresent(Blocks.DARK_OAK_SAPLING, foot);
        }
        helper.succeed();
    }

    private static BlockState wild(BlockState leaves) {
        return leaves.setValue(LeavesBlock.PERSISTENT, false).setValue(LeavesBlock.DISTANCE, 1);
    }

    private static Position at(GameTestHelper helper, int x, int y, int z) {
        return SettlementScanner.position(helper.absolutePos(new BlockPos(x, y, z)));
    }

    /**
     * Whether a position lies in this test's 16x6x10 {@code work_area}: neighbouring tests have fields
     * and trees too. Computed from {@code absolutePos}: vanilla's {@code relativePos} turns an unrotated test half round.
     */
    private static boolean inside(GameTestHelper helper, Position at) {
        var a = helper.absolutePos(BlockPos.ZERO);
        var b = helper.absolutePos(new BlockPos(15, 0, 9));
        return at.x() >= Math.min(a.getX(), b.getX()) && at.x() <= Math.max(a.getX(), b.getX())
                && at.z() >= Math.min(a.getZ(), b.getZ()) && at.z() <= Math.max(a.getZ(), b.getZ());
    }

    private static void ground(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(15, 5, 9))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(15, 0, 9))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
    }
}
