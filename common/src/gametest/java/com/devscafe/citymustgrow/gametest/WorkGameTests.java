package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.work.PhysicalWork;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;

/**
 * Villagers really fell natural trees, replant them, and the logs reach the village economy.
 *
 * <p>A single scenario on purpose: woodcutters search 32 blocks around and test batches run side
 * by side, so separate work tests would lend each other villagers and trees. The test village and
 * villager are removed at the end so they cannot shadow later tests either.
 */
final class WorkGameTests {

    private static final BlockPos CENTER = new BlockPos(2, 1, 2);
    /** Player build: the closest log column, with player-placed (persistent) leaves. */
    private static final BlockPos BUILD = new BlockPos(6, 1, 2);
    /** Natural tree, further away: the worker must skip the build and come here. */
    private static final BlockPos TREE = new BlockPos(12, 1, 6);
    private static final int TRUNK_HEIGHT = 4;
    private static final ResourceId OAK_LOG = ResourceId.parse("oak_log");

    private WorkGameTests() {
    }

    static void woodcutterFellsNaturalTreesButNeverPlayerBuilds(GameTestHelper helper) {
        buildGround(helper);
        var build = plantTree(helper, BUILD, true);
        var tree = plantTree(helper, TREE, false);
        var village = foundWoodcuttingVillage(helper, "Bosque Teste");
        var woodcutter = helper.spawn(EntityType.VILLAGER, CENTER.east());

        helper.succeedWhen(() -> {
            build.forEach(log -> helper.assertBlockPresent(Blocks.OAK_LOG, log));
            tree.forEach(log -> helper.assertBlockNotPresent(Blocks.OAK_LOG, log));
            helper.assertBlockPresent(Blocks.OAK_SAPLING, TREE);
            helper.assertTrue(village.stockpile().amount(OAK_LOG) == TRUNK_HEIGHT,
                    "village should have received " + TRUNK_HEIGHT + " logs, has " + village.stockpile().amount(OAK_LOG));
            helper.assertTrue(village.workLedger().delivered(PhysicalWork.WOODCUTTER) == TRUNK_HEIGHT,
                    "delivery should be recorded in the work ledger");
            removeAfterTest(helper, village, woodcutter);
        });
    }

    private static void removeAfterTest(GameTestHelper helper, Village village, Villager villager) {
        villages(helper).remove(village.id());
        villager.discard();
    }

    /**
     * A grass floor joining the village center and both trees, so the villager can walk over.
     * Stays inside the 16x6x10 {@code citymustgrow:work_area} structure: the grid lays tests out by
     * structure size, so anything outside it would overlap the neighbouring tests.
     */
    private static void buildGround(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(14, 0, 8))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
    }

    private static List<BlockPos> plantTree(GameTestHelper helper, BlockPos base, boolean persistentLeaves) {
        var trunk = IntStream.range(0, TRUNK_HEIGHT).mapToObj(base::above).toList();
        trunk.forEach(log -> helper.setBlock(log, Blocks.OAK_LOG));
        var leaves = Blocks.OAK_LEAVES.defaultBlockState()
                .setValue(LeavesBlock.PERSISTENT, persistentLeaves)
                .setValue(LeavesBlock.DISTANCE, 1);
        var top = trunk.getLast();
        List.of(top.above(), top.north(), top.south(), top.east(), top.west())
                .forEach(pos -> helper.setBlock(pos, leaves));
        return trunk;
    }

    private static Village foundWoodcuttingVillage(GameTestHelper helper, String name) {
        var level = helper.getLevel();
        var center = SettlementScanner.position(helper.absolutePos(CENTER));
        var village = Village.found(new VillageId(UUID.randomUUID()), VillageSite.at(center, Landscape.FOREST),
                name, level.getSeed(), level.getGameTime());
        village.growPopulation(1);
        village.updateHomes(1);
        village.workforce().assign(Map.of(PhysicalWork.WOODCUTTER, 1));
        villages(helper).save(village);
        return village;
    }
}
