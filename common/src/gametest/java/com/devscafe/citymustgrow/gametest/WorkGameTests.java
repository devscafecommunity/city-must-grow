package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.work.PhysicalWork;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.app.StorehouseKeeper;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LeavesBlock;

/**
 * Villagers really work: a farmer harvests ripe crops (and only ripe ones) and replants them, a
 * woodcutter fells natural trees (never player builds) and replants them; wheat reaches the
 * village as bread and logs as logs.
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
    private static final ResourceId BREAD = ResourceId.parse("bread");
    private static final ResourceId WHEAT = ResourceId.parse("wheat");
    /** Three ripe wheat (one bread), two ripe carrots and one young wheat plant. */
    private static final List<BlockPos> RIPE_WHEAT = List.of(new BlockPos(1, 1, 6), new BlockPos(2, 1, 6), new BlockPos(3, 1, 6));
    private static final List<BlockPos> RIPE_CARROTS = List.of(new BlockPos(2, 1, 7), new BlockPos(3, 1, 7));
    private static final BlockPos YOUNG_WHEAT = new BlockPos(1, 1, 7);
    private static final int YOUNG_AGE = 3;

    private WorkGameTests() {
    }

    static void villagersWorkFieldsAndForestButNeverPlayerBuilds(GameTestHelper helper) {
        buildGround(helper);
        var build = plantTree(helper, BUILD, true);
        var tree = plantTree(helper, TREE, false);
        plantField(helper);
        var village = foundWorkingVillage(helper, "Bosque Teste");
        var farmer = helper.spawn(EntityType.VILLAGER, CENTER.east());
        var woodcutter = helper.spawn(EntityType.VILLAGER, CENTER.south());

        helper.succeedWhen(() -> {
            build.forEach(log -> helper.assertBlockPresent(Blocks.OAK_LOG, log));
            tree.forEach(log -> helper.assertBlockNotPresent(Blocks.OAK_LOG, log));
            helper.assertBlockPresent(Blocks.OAK_SAPLING, TREE);
            // The village may already have spent two logs on its warehouse chest.
            long logs = village.stockpile().amount(OAK_LOG)
                    + village.storehouse().map(chest -> (long) StorehouseKeeper.CHEST_COST_LOGS).orElse(0L);
            helper.assertTrue(logs == TRUNK_HEIGHT, "village should have received " + TRUNK_HEIGHT + " logs, has " + logs);
            helper.assertTrue(village.workLedger().delivered(PhysicalWork.WOODCUTTER) == TRUNK_HEIGHT,
                    "woodcutting should be recorded in the work ledger");

            // Replanted crops may already have grown a stage by random ticks: "no longer ripe" it is.
            Stream.concat(RIPE_WHEAT.stream(), RIPE_CARROTS.stream()).forEach(crop -> helper.assertBlockProperty(
                    crop, CropBlock.AGE, age -> age < CropBlock.MAX_AGE, Component.literal("ripe crop not harvested")));
            helper.assertBlockProperty(YOUNG_WHEAT, CropBlock.AGE, age -> age >= YOUNG_AGE,
                    Component.literal("young crop must not be harvested"));
            helper.assertTrue(village.stockpile().amount(BREAD) == 1 && village.stockpile().amount(WHEAT) == 0,
                    "three wheat should have become one bread, stock is " + village.stockpile().snapshot());
            helper.assertTrue(village.workLedger().delivered(PhysicalWork.FARMER) >= 1,
                    "farming should be recorded in the work ledger");
            removeAfterTest(helper, village, farmer, woodcutter);
        });
    }

    private static void removeAfterTest(GameTestHelper helper, Village village, Villager... villagers) {
        villages(helper).remove(village.id());
        List.of(villagers).forEach(Villager::discard);
    }

    private static void plantField(GameTestHelper helper) {
        var ripeWheat = ((CropBlock) Blocks.WHEAT).getStateForAge(((CropBlock) Blocks.WHEAT).getMaxAge());
        var ripeCarrots = ((CropBlock) Blocks.CARROTS).getStateForAge(((CropBlock) Blocks.CARROTS).getMaxAge());
        Stream.of(RIPE_WHEAT.stream(), RIPE_CARROTS.stream(), Stream.of(YOUNG_WHEAT)).flatMap(crops -> crops)
                .forEach(crop -> helper.setBlock(crop.below(), Blocks.FARMLAND));
        RIPE_WHEAT.forEach(crop -> helper.setBlock(crop, ripeWheat));
        RIPE_CARROTS.forEach(crop -> helper.setBlock(crop, ripeCarrots));
        helper.setBlock(YOUNG_WHEAT, ((CropBlock) Blocks.WHEAT).getStateForAge(YOUNG_AGE));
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

    private static Village foundWorkingVillage(GameTestHelper helper, String name) {
        var level = helper.getLevel();
        var center = SettlementScanner.position(helper.absolutePos(CENTER));
        var village = Village.found(new VillageId(UUID.randomUUID()), VillageSite.at(center, Landscape.FOREST),
                name, level.getSeed(), level.getGameTime());
        village.growPopulation(2);
        village.updateHomes(2);
        village.workforce().assign(Map.of(PhysicalWork.FARMER, 1, PhysicalWork.WOODCUTTER, 1));
        villages(helper).save(village);
        return village;
    }
}
