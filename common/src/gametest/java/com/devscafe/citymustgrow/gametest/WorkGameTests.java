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
 * woodcutter fells natural trees (never player builds) and replants them, a miner quarries a
 * natural cliff (never the floor, never under a build, never next to the center); wheat reaches
 * the village as bread, logs as logs and stone as cobblestone.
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
    /**
     * Natural trees further still from the center: the woods are never cleared, the farthest two
     * stay (R1.8). Kept off the structure's edge, whose outside is not natural ground.
     */
    private static final List<BlockPos> STANDING = List.of(new BlockPos(11, 1, 8), new BlockPos(14, 1, 8));
    private static final int TRUNK_HEIGHT = 4;
    private static final ResourceId OAK_LOG = ResourceId.parse("oak_log");
    private static final ResourceId BREAD = ResourceId.parse("bread");
    private static final ResourceId WHEAT = ResourceId.parse("wheat");
    /** Three ripe wheat (one bread), two ripe carrots and one young wheat plant. */
    private static final List<BlockPos> RIPE_WHEAT = List.of(new BlockPos(1, 1, 6), new BlockPos(2, 1, 6), new BlockPos(3, 1, 6));
    private static final List<BlockPos> RIPE_CARROTS = List.of(new BlockPos(2, 1, 7), new BlockPos(3, 1, 7));
    private static final BlockPos YOUNG_WHEAT = new BlockPos(1, 1, 7);
    private static final int YOUNG_AGE = 3;
    /** A natural stone cliff, 2 deep, 4 wide, 3 high, far enough from the center to be quarried. */
    private static final List<BlockPos> CLIFF = BlockPos.betweenClosedStream(new BlockPos(13, 1, 0), new BlockPos(14, 3, 3))
            .map(BlockPos::immutable).toList();
    /** Holds up planks (something built): must never be mined. */
    private static final BlockPos HOLDS_A_BUILD = new BlockPos(14, 3, 3);
    /** Exposed stone next to the village center: the village's own ground is left alone. */
    private static final BlockPos NEAR_CENTER = new BlockPos(0, 1, 0);
    /** A one-block step in the ground: walking ground is never lowered. */
    private static final BlockPos STEP = new BlockPos(14, 1, 7);
    private static final ResourceId COBBLESTONE = ResourceId.parse("cobblestone");

    private WorkGameTests() {
    }

    static void villagersWorkFieldsAndForestButNeverPlayerBuilds(GameTestHelper helper) {
        buildGround(helper);
        var build = plantTree(helper, BUILD, true);
        var tree = plantTree(helper, TREE, false);
        var standing = STANDING.stream().flatMap(base -> plantSlimTree(helper, base).stream()).toList();
        plantField(helper);
        buildCliff(helper);
        var natural = new com.devscafe.citymustgrow.common.work.LevelForest(helper.getLevel())
                .treesNear(SettlementScanner.position(helper.absolutePos(CENTER)), 32)
                .map(found -> found.base())
                .toList();
        helper.assertTrue(natural.size() >= 3, "the natural tree and the two standing ones are trees: " + natural);
        var village = foundWorkingVillage(helper, "Bosque Teste");
        var farmer = helper.spawn(EntityType.VILLAGER, CENTER.east());
        var woodcutter = helper.spawn(EntityType.VILLAGER, CENTER.south());
        var miner = helper.spawn(EntityType.VILLAGER, CENTER.north());

        helper.succeedWhen(() -> {
            build.forEach(log -> helper.assertBlockPresent(Blocks.OAK_LOG, log));
            tree.forEach(log -> helper.assertBlockNotPresent(Blocks.OAK_LOG, log));
            standing.forEach(log -> helper.assertBlockPresent(Blocks.OAK_LOG, log));
            // Replanted where no other trunk stands within two blocks: the standing trees push it aside.
            helper.assertTrue(BlockPos.betweenClosedStream(TREE.offset(-3, 0, -3), TREE.offset(3, 0, 3))
                    .anyMatch(spot -> helper.getBlockState(spot).is(Blocks.OAK_SAPLING)), "the tree should be replanted nearby");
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

            CLIFF.stream().filter(block -> !block.equals(HOLDS_A_BUILD))
                    .forEach(block -> helper.assertBlockNotPresent(Blocks.STONE, block));
            helper.assertBlockPresent(Blocks.STONE, HOLDS_A_BUILD);
            helper.assertBlockPresent(Blocks.OAK_PLANKS, HOLDS_A_BUILD.above());
            CLIFF.stream().map(block -> block.atY(0)).forEach(floor -> helper.assertBlockPresent(Blocks.STONE, floor));
            helper.assertBlockPresent(Blocks.STONE, NEAR_CENTER);
            helper.assertBlockPresent(Blocks.STONE, STEP);
            helper.assertTrue(village.workLedger().delivered(PhysicalWork.MINER) == CLIFF.size() - 1,
                    "every quarried block should be delivered, ledger has " + village.workLedger().delivered(PhysicalWork.MINER));
            helper.assertTrue(village.stockpile().amount(COBBLESTONE) == CLIFF.size() - 1, "stone becomes cobblestone");
            removeAfterTest(helper, village, farmer, woodcutter, miner);
        });
    }

    private static void removeAfterTest(GameTestHelper helper, Village village, Villager... villagers) {
        villages(helper).remove(village.id());
        List.of(villagers).forEach(Villager::discard);
    }

    private static void buildCliff(GameTestHelper helper) {
        CLIFF.forEach(block -> {
            helper.setBlock(block, Blocks.STONE);
            helper.setBlock(block.atY(0), Blocks.STONE);
        });
        helper.setBlock(HOLDS_A_BUILD.above(), Blocks.OAK_PLANKS);
        helper.setBlock(NEAR_CENTER, Blocks.STONE);
        helper.setBlock(STEP, Blocks.STONE);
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
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(15, 0, 9))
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

    /** A tree with its leaves only on top, so nothing is set outside the test's structure. */
    private static List<BlockPos> plantSlimTree(GameTestHelper helper, BlockPos base) {
        var trunk = IntStream.range(0, TRUNK_HEIGHT).mapToObj(base::above).toList();
        trunk.forEach(log -> helper.setBlock(log, Blocks.OAK_LOG));
        helper.setBlock(trunk.getLast().above(), Blocks.OAK_LEAVES.defaultBlockState()
                .setValue(LeavesBlock.PERSISTENT, false).setValue(LeavesBlock.DISTANCE, 1));
        return trunk;
    }

    private static Village foundWorkingVillage(GameTestHelper helper, String name) {
        var level = helper.getLevel();
        var center = SettlementScanner.position(helper.absolutePos(CENTER));
        var village = Village.found(new VillageId(UUID.randomUUID()), VillageSite.at(center, Landscape.FOREST),
                name, level.getSeed(), level.getGameTime());
        village.growPopulation(3);
        village.updateHomes(3);
        village.workforce().assign(Map.of(PhysicalWork.FARMER, 1, PhysicalWork.WOODCUTTER, 1, PhysicalWork.MINER, 1));
        villages(helper).save(village);
        GameTestSupport.garrisoned(helper, village);
        return village;
    }
}
