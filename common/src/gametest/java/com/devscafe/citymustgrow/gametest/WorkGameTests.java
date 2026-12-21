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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import com.devscafe.citymustgrow.common.actor.Actor;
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
        var farmer = GameTestSupport.townsfolk(helper, CENTER.east());
        var woodcutter = GameTestSupport.townsfolk(helper, CENTER.south());
        var miner = GameTestSupport.townsfolk(helper, CENTER.north());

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

    /**
     * Decision §3: a trade with tools is an office. An inhabitant of the village given the
     * woodcutter's job takes up the office and works as a woodcutter actor (the same body),
     * the same inhabitant still counts, and the wood is delivered as before.
     */
    static void anInhabitantGivenAToolTradeWorksAsAnActor(GameTestHelper helper) {
        buildGround(helper);
        var tree = plantTree(helper, TREE, false);
        // The woodcutters keep the last trees around standing: these two are those.
        STANDING.forEach(base -> plantSlimTree(helper, base));
        var level = helper.getLevel();
        // As in the test above: three people, a farmer, a woodcutter and a miner wanted (the daily
        // simulation keeps that for three). Here all three are inhabitants with a villager.
        var village = foundWorkingVillage(helper, "Lenha Teste");
        // Fed: a hungry test village would draw the caravans of the caravan tests nearby.
        village.stockpile().deposit(BREAD, 64);
        var villagers = List.of(GameTestSupport.townsfolk(helper, CENTER.east()), GameTestSupport.townsfolk(helper, CENTER.south()),
                GameTestSupport.townsfolk(helper, CENTER.north()));
        var people = village.census().livingPeople();
        for (int i = 0; i < villagers.size(); i++) {
            village.census().bind(people.get(i).id(), villagers.get(i).getUUID());
        }
        villages(helper).save(village);

        helper.succeedWhen(() -> {
            var woodcutter = village.census().serving().stream()
                    .filter(person -> person.office().map(Object::toString).equals(java.util.Optional.of("citymustgrow:woodcutter")))
                    .findFirst();
            helper.assertTrue(woodcutter.isPresent(), "an inhabitant took up the woodcutter's office: " + village.census().serving());
            var body = woodcutter.get().body().map(level::getEntity).orElse(null);
            helper.assertTrue(body instanceof com.devscafe.citymustgrow.common.actor.Actor actor && actor.isAlive(),
                    "it works as an actor, got " + body);
            helper.assertTrue(villagers.stream().noneMatch(Actor::townsfolk), "every one of them took up an office with tools");
            helper.assertTrue(village.population() == 3, "they still count, got " + village.population());
            var actor = (com.devscafe.citymustgrow.common.actor.Actor) body;
            tree.forEach(log -> helper.assertTrue(!helper.getBlockState(log).is(Blocks.OAK_LOG), "the tree is felled; woodcutter at "
                    + helper.relativePos(actor.blockPosition()) + " navigating " + !actor.getNavigation().isDone()
                    + " under orders " + actor.underOrders() + ", ledger " + village.workLedger().delivered(PhysicalWork.WOODCUTTER)
                    + ", stock " + village.stockpile().snapshot()));
            helper.assertTrue(village.workLedger().delivered(PhysicalWork.WOODCUTTER) == TRUNK_HEIGHT,
                    "the wood is delivered, ledger has " + village.workLedger().delivered(PhysicalWork.WOODCUTTER));
            villages(helper).remove(village.id());
            village.census().serving().forEach(person -> person.body().map(level::getEntity).ifPresent(Entity::discard));
        });
    }

    /**
     * The land before the stalls (playtest 2026-12-19, a vanilla village taken in): every grown-up
     * came with a trade of their own, so nobody was unemployed, nobody felled or quarried, nothing
     * was ever built and the village stood still. Now each land trade nobody holds takes one of
     * them: the woodcutter's office is taken up, the wood comes in, and the craftsman's own trade is
     * remembered for when the land no longer needs them.
     */
    static void aVillageOfCraftsmenSendsSomeoneToTheLand(GameTestHelper helper) {
        buildGround(helper);
        var tree = plantTree(helper, TREE, false);
        STANDING.forEach(base -> plantSlimTree(helper, base));
        var level = helper.getLevel();
        var village = foundWorkingVillage(helper, "Bancas Teste");
        village.stockpile().deposit(BREAD, 64);
        var professions = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.VILLAGER_PROFESSION);
        var trades = List.of(VillagerProfession.FISHERMAN, VillagerProfession.FISHERMAN, VillagerProfession.LIBRARIAN);
        var spots = List.of(CENTER.east(), CENTER.south(), CENTER.north());
        var craftsmen = IntStream.range(0, trades.size()).mapToObj(i -> {
            var actor = GameTestSupport.townsfolk(helper, spots.get(i));
            actor.setVillagerData(actor.getVillagerData().withProfession(professions.getOrThrow(trades.get(i))));
            return actor;
        }).toList();
        var people = village.census().livingPeople();
        for (int i = 0; i < craftsmen.size(); i++) {
            village.census().bind(people.get(i).id(), craftsmen.get(i).getUUID());
        }
        villages(helper).save(village);

        helper.succeedWhen(() -> {
            var woodcutter = village.census().serving().stream()
                    .filter(person -> person.office().map(Object::toString).equals(java.util.Optional.of("citymustgrow:woodcutter")))
                    .findFirst();
            helper.assertTrue(woodcutter.isPresent(), "a craftsman took up the woodcutter's office: " + village.census().serving());
            helper.assertTrue(woodcutter.get().trade().isPresent(), "and their own trade is remembered: " + woodcutter.get());
            tree.forEach(log -> helper.assertBlockNotPresent(Blocks.OAK_LOG, log));
            helper.assertTrue(village.workLedger().delivered(PhysicalWork.WOODCUTTER) == TRUNK_HEIGHT,
                    "the wood is delivered, ledger has " + village.workLedger().delivered(PhysicalWork.WOODCUTTER));
            villages(helper).remove(village.id());
            village.census().serving().forEach(person -> person.body().map(level::getEntity).ifPresent(Entity::discard));
            craftsmen.forEach(Entity::discard);
        });
    }

    /**
     * A gatherer is one of the people: at night it goes home, to a bed of the village, through the
     * door of the house (an actor opens doors), instead of strolling the square with its axe.
     */
    static void atNightAGathererGoesHomeToABedThroughTheDoor(GameTestHelper helper) {
        aGathererGoesHome(helper, "Descanso Teste", village -> { });
    }

    /**
     * By day too, while the village takes shelter: the alarm sounds, and the gatherer goes home as the villagers do.
     */
    static void underAlarmAGathererGoesHomeToo(GameTestHelper helper) {
        var defense = com.devscafe.citymustgrow.common.CityMustGrow.running().orElseThrow().runtime().orElseThrow()
                .dimension(helper.getLevel().dimension()).orElseThrow().defense();
        aGathererGoesHome(helper, "Alarme Descanso Teste", village -> helper.onEachTick(() -> defense.soundAlarm(village)));
    }

    /**
     * Fixes the walled-town bug the player asked about: "sem casa reúnem-se no centro (bem), mas os
     * que têm casa deviam ir para casa, não ficar também amontoados". {@code sendHome} used to
     * round-robin EVERY gatherer onto the beds nearest the village's center: a gatherer that spends
     * its day on the far side of the village, near its OWN house, still got funnelled to whichever
     * bed was closest to the bell. It now goes to the free bed nearest to where it actually stands.
     */
    static void aGathererWithAHouseOfItsOwnGoesThereNotTheBedNearestTheSquare(GameTestHelper helper) {
        buildGround(helper);
        var bedNearCenter = new BlockPos(1, 1, 1);
        var bedFarFromCenter = new BlockPos(13, 1, 8);
        // Closer to the far bed than to the one nearest the square (4 blocks vs ~11).
        var workSpot = new BlockPos(9, 1, 8);
        var head = net.minecraft.world.level.block.state.properties.BedPart.HEAD;
        helper.setBlock(bedNearCenter, Blocks.RED_BED.defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.PART, head));
        helper.setBlock(bedFarFromCenter, Blocks.RED_BED.defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.PART, head));
        var level = helper.getLevel();
        // The village's center sits right by the near bed: a village with no memory of its own would
        // send anyone home there first (the old, buggy "nearest the square" order).
        var village = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(bedNearCenter)), Landscape.FOREST),
                "Casa Longe Teste", level.getSeed(), level.getGameTime());
        village.growPopulation(1);
        village.stockpile().deposit(BREAD, 64);
        villages(helper).save(village);
        GameTestSupport.garrisoned(helper, village);

        var persona = new com.devscafe.citymustgrow.common.actor.Persona(ResourceId.parse("citymustgrow:woodcutter"), "x", 0,
                new java.util.EnumMap<net.minecraft.world.entity.EquipmentSlot, net.minecraft.world.item.Item>(
                        net.minecraft.world.entity.EquipmentSlot.class), 1f, 20, 1, false, java.util.Optional.empty());
        // Standing on the far side (as it would be, having worked that side of the village all day).
        var woodcutter = com.devscafe.citymustgrow.common.actor.Actor.spawn(level, persona, helper.absolutePos(workSpot));
        woodcutter.serve(village.id(), village.name(), persona);

        var farBed = helper.absolutePos(bedFarFromCenter);
        var nearBed = helper.absolutePos(bedNearCenter);
        helper.succeedWhen(() -> {
            var at = woodcutter.blockPosition();
            helper.assertTrue(at.distManhattan(farBed) <= 2, "at night it should settle by the bed nearest to it, "
                    + at.subtract(farBed) + " from the far one (" + at.distManhattan(nearBed)
                    + " from the one nearest the square instead), navigating " + !woodcutter.getNavigation().isDone()
                    + ", under orders " + woodcutter.underOrders());
            woodcutter.discard();
            villages(helper).remove(village.id());
            helper.setBlock(bedNearCenter, Blocks.AIR);
            helper.setBlock(bedFarFromCenter, Blocks.AIR);
        });
    }

    private static void aGathererGoesHome(GameTestHelper helper, String name, java.util.function.Consumer<Village> then) {
        buildGround(helper);
        // A hut of planks, 5 by 5, its door in the west wall, a bed against the east one.
        var from = new BlockPos(10, 1, 2);
        var to = new BlockPos(14, 4, 6);
        BlockPos.betweenClosed(from, to).forEach(pos -> {
            boolean shell = pos.getX() == from.getX() || pos.getX() == to.getX() || pos.getZ() == from.getZ()
                    || pos.getZ() == to.getZ() || pos.getY() == to.getY();
            if (shell) {
                helper.setBlock(pos.immutable(), Blocks.OAK_PLANKS);
            }
        });
        var door = Blocks.OAK_DOOR.defaultBlockState().setValue(net.minecraft.world.level.block.DoorBlock.FACING,
                net.minecraft.core.Direction.EAST);
        helper.setBlock(new BlockPos(10, 1, 4), door);
        helper.setBlock(new BlockPos(10, 2, 4), door.setValue(net.minecraft.world.level.block.DoorBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        var bed = new BlockPos(13, 1, 4);
        helper.setBlock(bed, Blocks.RED_BED.defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.PART,
                net.minecraft.world.level.block.state.properties.BedPart.HEAD));
        var level = helper.getLevel();
        // Its center by the hut: of the beds around (other tests leave theirs), the hut's is the nearest.
        var village = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(new BlockPos(8, 1, 4))), Landscape.FOREST),
                name, level.getSeed(), level.getGameTime());
        village.growPopulation(1);
        village.stockpile().deposit(BREAD, 64);
        villages(helper).save(village);
        GameTestSupport.garrisoned(helper, village);
        var persona = new com.devscafe.citymustgrow.common.actor.Persona(ResourceId.parse("citymustgrow:woodcutter"), "x", 0,
                new java.util.EnumMap<net.minecraft.world.entity.EquipmentSlot, net.minecraft.world.item.Item>(
                        net.minecraft.world.entity.EquipmentSlot.class), 1f, 20, 1, false, java.util.Optional.empty());
        var woodcutter = com.devscafe.citymustgrow.common.actor.Actor.spawn(level, persona, helper.absolutePos(new BlockPos(4, 1, 4)));
        woodcutter.serve(village.id(), village.name(), persona);
        then.accept(village);

        // In the world's own coordinates: the arena may be turned.
        var corner = helper.absolutePos(from);
        var opposite = helper.absolutePos(to);
        var bedAt = helper.absolutePos(bed);
        helper.succeedWhen(() -> {
            var at = woodcutter.blockPosition();
            helper.assertTrue(at.getX() > Math.min(corner.getX(), opposite.getX()) && at.getX() < Math.max(corner.getX(), opposite.getX())
                            && at.getZ() > Math.min(corner.getZ(), opposite.getZ()) && at.getZ() < Math.max(corner.getZ(), opposite.getZ()),
                    "the woodcutter is home, in the hut; it is " + at.subtract(bedAt) + " from its bed, navigating "
                            + !woodcutter.getNavigation().isDone() + ", under orders " + woodcutter.underOrders());
            helper.assertTrue(at.distManhattan(bedAt) <= 2, "by the bed, " + at.subtract(bedAt) + " from it");
            woodcutter.discard();
            villages(helper).remove(village.id());
            // The bed would stay a point of interest of the land the tests of later batches stand on, and the hut in their way.
            BlockPos.betweenClosed(from, to).forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        });
    }

    private static void removeAfterTest(GameTestHelper helper, Village village, Actor... villagers) {
        villages(helper).remove(village.id());
        List.of(villagers).forEach(Actor::discard);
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
