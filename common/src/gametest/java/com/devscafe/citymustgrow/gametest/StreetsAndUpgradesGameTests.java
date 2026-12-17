package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.garrisoned;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.building.LevelConstruction;
import com.devscafe.citymustgrow.common.building.LevelItemGroups;
import com.devscafe.citymustgrow.common.building.TemplateBlueprints;
import com.devscafe.citymustgrow.common.building.WorksSavedData;
import com.devscafe.citymustgrow.common.content.ContentLoader;
import com.devscafe.citymustgrow.common.planning.LevelTerrain;
import com.devscafe.citymustgrow.common.work.LevelCartography;
import com.devscafe.citymustgrow.common.work.StreetsSavedData;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.app.ConstructionService;
import com.devscafe.citymustgrow.core.app.VillageDesigns;
import com.devscafe.citymustgrow.core.building.BuildOrder;
import com.devscafe.citymustgrow.core.building.BuilderTask;
import com.devscafe.citymustgrow.core.building.Look;
import com.devscafe.citymustgrow.core.building.Orientation;
import com.devscafe.citymustgrow.core.building.Placement;
import com.devscafe.citymustgrow.core.planning.LotPlanner;
import com.devscafe.citymustgrow.core.planning.Terrain;
import com.devscafe.citymustgrow.core.rules.VillageWork;
import com.devscafe.citymustgrow.core.structure.HouseGenerator;
import com.devscafe.citymustgrow.core.structure.StructureRecipe;
import com.devscafe.citymustgrow.core.structure.Structures;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.devscafe.citymustgrow.core.work.WorkerBody;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;

/**
 * Village progression, step 5: a town paves its main street, from its square to its gates, and a
 * house is improved where it stands.
 */
final class StreetsAndUpgradesGameTests {

    private static final ResourceId COBBLESTONE = ResourceId.parse("cobblestone");
    private static final ResourceId STONE_BRICKS = ResourceId.parse("stone_bricks");
    private static final ResourceId SMOOTH_STONE = ResourceId.parse("smooth_stone");
    private static final ResourceId OAK_PLANKS = ResourceId.parse("oak_planks");
    private static final ResourceId LANTERN = ResourceId.parse("lantern");
    private static final ResourceId HOUSE = ResourceId.parse("citymustgrow:house");
    private static final ResourceId IMPROVED_HOUSE = ResourceId.parse("citymustgrow:improved_house");
    private static final ResourceId TWO_STOREY_HOUSE = ResourceId.parse("citymustgrow:two_storey_house");
    private static final ResourceId SMALL = ResourceId.parse("village/plains/houses/plains_small_house_1");
    private static final ResourceId MEDIUM = ResourceId.parse("village/plains/houses/plains_medium_house_2");
    /** The big arena: the ring, a dozen blocks round the hall, stays inside it. */
    private static final int BIG = 47;
    private static final int BIG_ROOF = 8;
    private static final int ROOF = 12;

    private StreetsAndUpgradesGameTests() {
    }

    /**
     * A village walks on beaten earth; a town cobbles its main street between curbs, column by
     * column from its stock, from the plaza out to its gates, with a lamp now and then; a city
     * makes it an avenue of stone bricks. The street is a way from then on: no lot is planned on it.
     */
    /**
     * A column of the street nobody could get to is left for later (the cartographer goes on with
     * the rest, and then with the wall); and snow fallen on the street is not work to do.
     */
    /**
     * An improvement given up (stalled) stays as far as it got, and the village keeps it as its
     * work: repaired, and improved again later, instead of known as nothing at all.
     */
    static void anImprovementGivenUpStaysTheVillagesWork(GameTestHelper helper) {
        var level = helper.getLevel();
        var center = helper.absolutePos(new BlockPos(4, 1, 4));
        var village = Village.found(new VillageId(UUID.randomUUID()), VillageSite.at(SettlementScanner.position(center), Landscape.PLAINS),
                "Meia Obra", level.getSeed(), level.getGameTime());
        var old = new Lot(com.devscafe.citymustgrow.api.ResourceId.parse("citymustgrow:house"), new Position(center.getX(), center.getY(), center.getZ()), 5, 5);
        var grown = new Lot(com.devscafe.citymustgrow.api.ResourceId.parse("citymustgrow:big_house"), old.origin(), 7, 7);
        village.plan().add(grown);
        village.startConstruction(com.devscafe.citymustgrow.core.village.Construction.upgrade(grown,
                com.devscafe.citymustgrow.api.ResourceId.parse("citymustgrow:big_house_test"), 1,
                new com.devscafe.citymustgrow.core.village.Construction.Replaced(old,
                        com.devscafe.citymustgrow.api.ResourceId.parse("citymustgrow:house_test"), 1)));
        villages(helper).save(village);
        var dimension = com.devscafe.citymustgrow.common.CityMustGrow.running().orElseThrow().runtime().orElseThrow()
                .dimension(level.dimension()).orElseThrow();

        var refund = dimension.abandonWork(village);
        var works = level.getDataStorage().computeIfAbsent(com.devscafe.citymustgrow.common.building.WorksSavedData.TYPE);
        var kept = works.of(village.id());
        works.forget(village.id(), grown);
        villages(helper).remove(village.id());

        helper.assertTrue(refund.isPresent() && village.construction().isEmpty(), "the improvement is given up");
        helper.assertTrue(kept.size() == 1 && kept.getFirst().lot().equals(grown)
                        && kept.getFirst().blueprint().toString().equals("citymustgrow:big_house_test") && kept.getFirst().rotation() == 1,
                "the village keeps the improved building, as far as it got, as its work: " + kept);
        helper.succeed();
    }

    static void aStreetNobodyCanGetToIsLeftForLaterAndSnowOnItIsNoWork(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, BIG_ROOF, 0), new BlockPos(BIG, BIG_ROOF, BIG))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(BIG, 0, BIG))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        var level = helper.getLevel();
        var center = helper.absolutePos(new BlockPos(24, 1, 24));
        var village = Village.found(new VillageId(UUID.randomUUID()), VillageSite.at(SettlementScanner.position(center), Landscape.PLAINS),
                "Nevada", level.getSeed(), level.getGameTime());
        villages(helper).save(village);
        garrisoned(helper, village);
        var hall = helper.absolutePos(new BlockPos(23, 0, 23));
        village.plan().add(new Lot(VillageLevel.TOWN_HALL, new Position(hall.getX(), hall.getY(), hall.getZ()), 3, 3));
        village.raiseLevel(VillageLevel.TOWN);
        village.stockpile().deposit(COBBLESTONE, 2_000);
        village.stockpile().deposit(STONE_BRICKS, 2_000);
        village.stockpile().deposit(SMOOTH_STONE, 500);
        village.stockpile().deposit(OAK_PLANKS, 100);
        village.stockpile().deposit(LANTERN, 50);
        var cartography = new LevelCartography(level).orderedBy((asked, work) -> work == VillageWork.STREETS);

        var first = cartography.next(village, center);
        first.ifPresent(spot -> cartography.giveUp(village, spot));
        var second = cartography.next(village, center);
        pave(cartography, village, center);
        var after = cartography.next(village, center);
        // Where a road clears the air over it, a weed is in its way; snow fallen on it and water are not.
        var works = new com.devscafe.citymustgrow.common.network.LevelRoadWorks(level);
        var over = center.offset(0, 0, 6);
        var clearing = new com.devscafe.citymustgrow.core.app.RoadDressings.Work(over.getX(), over.getY(), over.getZ(),
                com.devscafe.citymustgrow.core.structure.Role.CLEAR, "minecraft:air", Placement.Kind.AIR, Optional.empty());
        level.setBlockAndUpdate(over, Blocks.SHORT_GRASS.defaultBlockState());
        boolean weeded = works.isToDo(clearing, at -> false);
        level.setBlockAndUpdate(over, Blocks.SNOW.defaultBlockState());
        boolean snowIsWork = works.isToDo(clearing, at -> false);
        level.setBlockAndUpdate(over, Blocks.WATER.defaultBlockState());
        boolean waterIsWork = works.isToDo(clearing, at -> false);
        level.setBlockAndUpdate(over, Blocks.AIR.defaultBlockState());
        villages(helper).remove(village.id());
        // The street is taken up again: a paved way left here would be a gate in a neighbouring test's ring.
        BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(BIG, BIG_ROOF, BIG))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(BIG, 0, BIG))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));

        helper.assertTrue(first.isPresent(), "a town has a street to pave");
        helper.assertTrue(second.isPresent() && !second.equals(first),
                "a column nobody could get to is left, and the cartographer goes to another: " + first + " then " + second);
        helper.assertTrue(after.isEmpty(), "with the rest paved, the column given up is still left for later: " + after);
        helper.assertTrue(weeded, "a weed grown on the street is cleared");
        helper.assertTrue(!snowIsWork && !waterIsWork, "snow fallen on the street is no work, nor water run over it: snow "
                + snowIsWork + ", water " + waterIsWork);
        helper.succeed();
    }

    static void aTownPavesItsMainStreetAndACityCobblesIt(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, BIG_ROOF, 0), new BlockPos(BIG, BIG_ROOF, BIG))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(BIG, 0, BIG))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        var level = helper.getLevel();
        var center = helper.absolutePos(new BlockPos(24, 1, 24));
        var village = Village.found(new VillageId(UUID.randomUUID()), VillageSite.at(SettlementScanner.position(center), Landscape.PLAINS),
                "Calçada", level.getSeed(), level.getGameTime());
        villages(helper).save(village);
        garrisoned(helper, village);
        var hall = helper.absolutePos(new BlockPos(23, 0, 23));
        village.plan().add(new Lot(VillageLevel.TOWN_HALL, new Position(hall.getX(), hall.getY(), hall.getZ()), 3, 3));
        village.raiseLevel(VillageLevel.VILLAGE);
        village.stockpile().deposit(COBBLESTONE, 2_000);
        village.stockpile().deposit(STONE_BRICKS, 2_000);
        village.stockpile().deposit(SMOOTH_STONE, 500);
        village.stockpile().deposit(OAK_PLANKS, 100);
        village.stockpile().deposit(LANTERN, 50);
        var cartography = new LevelCartography(level);
        var streets = StreetsSavedData.of(level);

        if (cartography.streetsMissing(village) != 0 || cartography.next(village, center).isPresent()) {
            villages(helper).remove(village.id());
            helper.fail("a village paves nothing: it walks on beaten earth");
        }
        village.raiseLevel(VillageLevel.TOWN);
        int planned = cartography.streetsMissing(village);
        cartography.orderedBy((asked, work) -> work != VillageWork.STREETS && work != VillageWork.WALL);
        boolean unasked = cartography.next(village, center).isEmpty();
        cartography.orderedBy((asked, work) -> work != VillageWork.WALL);
        int columns = pave(cartography, village, center);
        var laid = streets.blocks(village.id());
        boolean allPaving = !laid.isEmpty() && laid.stream().allMatch(at -> StreetsSavedData.isPaving(level.getBlockState(pos(at))));
        boolean ways = laid.stream().filter(at -> level.getBlockState(pos(at).above()).isAir())
                .allMatch(at -> new LevelTerrain(level).column(at.x(), at.z()).surface() == Terrain.Surface.WAY);
        // Out of the plaza, on one of the four lines through the center, the street runs.
        boolean onAnAxis = List.of(center.offset(0, -1, 6), center.offset(0, -1, -6), center.offset(6, -1, 0), center.offset(-6, -1, 0))
                .stream().anyMatch(at -> level.getBlockState(at).is(Blocks.COBBLESTONE));
        boolean curbs = laid.stream().anyMatch(at -> level.getBlockState(pos(at)).is(Blocks.STONE_BRICK_SLAB));
        boolean plazaLeft = !level.getBlockState(center.offset(0, -1, 3)).is(Blocks.COBBLESTONE);
        long stone = village.stockpile().amount(COBBLESTONE);
        int leftForATown = cartography.streetsMissing(village);

        village.raiseLevel(VillageLevel.CITY);
        int toAvenue = cartography.streetsMissing(village);
        int avenue = pave(cartography, village, center);
        boolean bricks = List.of(center.offset(0, -1, 6), center.offset(0, -1, -6), center.offset(6, -1, 0), center.offset(-6, -1, 0))
                .stream().anyMatch(at -> level.getBlockState(at).is(Blocks.STONE_BRICKS));
        int leftForACity = cartography.streetsMissing(village);
        villages(helper).remove(village.id());

        helper.assertTrue(planned >= 12, "a town has a main street to pave, planned " + planned + " columns");
        helper.assertTrue(unasked, "the cartographer paves only while a need asks for the street");
        helper.assertTrue(columns == planned, "every column planned is laid: planned " + planned + ", laid " + columns);
        helper.assertTrue(allPaving, "what is remembered of the street is its paving and its curbs");
        helper.assertTrue(ways, "the street is a way: no lot is planned on it");
        helper.assertTrue(onAnAxis && plazaLeft, "the street runs from the plaza's edge towards a gate, the plaza left as it is");
        helper.assertTrue(curbs, "a town's cobbles run between curbs topped with a slab");
        helper.assertTrue(stone < 2_000, "the cobbles are paid from the stock, left " + stone);
        helper.assertTrue(leftForATown == 0, "nothing left to pave for a town, " + leftForATown);
        helper.assertTrue(toAvenue > 0 && avenue > 0 && bricks && leftForACity == 0,
                "a city makes the street an avenue: " + toAvenue + " columns to redo, " + avenue + " redone, " + leftForACity + " left");
        helper.succeed();
    }

    /** The cartographer paves until nothing is left (or the stock runs out); how many blocks it laid. */
    private static int pave(LevelCartography cartography, Village village, BlockPos near) {
        int laid = 0;
        for (int i = 0; i < 1_500; i++) {
            var next = cartography.next(village, near);
            if (next.isEmpty() || !cartography.build(village, next.get())) {
                break;
            }
            laid++;
        }
        return laid;
    }

    /**
     * A house the village built is improved where it stands: the lot grows into the free ground
     * beside it, the builder takes the old house's blocks out of the way as the new one goes up,
     * nothing of the old one is left, the village pays only the difference, and its people count
     * as housed while the work lasts.
     */
    static void aHouseIsImprovedWhereItStands(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(23, ROOF, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(23, 0, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        var level = helper.getLevel();
        var blueprints = new TemplateBlueprints(level.getServer());
        var small = blueprints.find(SMALL).orElseThrow();
        var medium = blueprints.find(MEDIUM).orElseThrow();
        var materials = ContentLoader.load(level.getServer().getResourceManager(), 2, problem -> { }).materials();
        var center = helper.absolutePos(new BlockPos(12, 1, 12));
        var village = Village.found(new VillageId(UUID.randomUUID()), VillageSite.at(SettlementScanner.position(center), Landscape.PLAINS),
                "Melhoria", level.getSeed(), level.getGameTime());
        villages(helper).save(village);
        garrisoned(helper, village);
        for (var item : List.of("oak_log", "cobblestone", "coal", "white_wool", "glass", "sand", "wheat", "iron_ingot")) {
            village.stockpile().deposit(ResourceId.parse(item), 2_000);
        }
        var service = new ConstructionService(villages(helper), new LotPlanner(new LotPlanner.Settings(8, 3, 1, 2, 1)), materials,
                new LevelItemGroups());
        var world = new LevelConstruction(level, blueprints);
        var works = level.getDataStorage().computeIfAbsent(WorksSavedData.TYPE);
        var terrain = new LevelTerrain(level);

        var started = service.start(village, HOUSE, small.blueprint(), terrain);
        var first = village.construction().orElseThrow();
        var oldLot = first.lot();
        build(village, small.blueprint(), BuildOrder.steps(small.blueprint()), world);
        service.finish(village);
        works.finished(village.id(), oldLot, small.blueprint().id(), first.rotation());
        int bedsBefore = beds(level, oldLot, small.blueprint().height());

        long stockBefore = total(village);
        var outcome = service.upgrade(village, oldLot, small.blueprint(), first.rotation(), IMPROVED_HOUSE, medium.blueprint(), terrain);
        long paid = stockBefore - total(village);
        if (started != ConstructionService.Outcome.STARTED || outcome != ConstructionService.Outcome.STARTED) {
            villages(helper).remove(village.id());
            helper.fail("the house should start (" + started + ") and then be improved (" + outcome + ")");
        }
        works.forget(village.id(), oldLot);
        var site = village.construction().orElseThrow();
        var lot = site.lot();
        // Its people count as housed while the work lasts: the count of beds never falls.
        var growth = CityMustGrow.running().orElseThrow().runtime().orElseThrow().dimension(level.dimension()).orElseThrow().growth();
        village.updateHomes(9);
        growth.countHomes(village);
        int homesDuring = village.homes();
        var old = site.replaces().orElseThrow();
        build(village, medium.blueprint(), BuildOrder.upgrade(medium.blueprint(), lot, site.rotation(), small.blueprint(),
                old.lot(), old.rotation()), world.replacing(old));
        service.finish(village);
        growth.countHomes(village);
        int homesAfter = village.homes();

        // Every block of the new house is there, and nothing of the old one where the new one has none.
        var wrong = new ArrayList<String>();
        var covered = new java.util.HashSet<BlockPos>();
        for (var placement : medium.blueprint().placements()) {
            var at = pos(Orientation.place(lot, medium.blueprint(), site.rotation(), placement));
            covered.add(at);
            var wanted = medium.palette().get(placement.state());
            boolean there = placement.kind() == Placement.Kind.AIR
                    ? level.getBlockState(at).isAir() || level.getBlockState(at).canBeReplaced()
                    : level.getBlockState(at).is(wanted.getBlock());
            if (!there) {
                wrong.add(at.toShortString() + " wants " + wanted.getBlock() + " has " + level.getBlockState(at).getBlock());
            }
        }
        var leftovers = small.blueprint().placements().stream()
                .filter(placement -> placement.kind().builds())
                .filter(placement -> !small.palette().get(placement.state()).is(BlockTags.DIRT))
                .map(placement -> pos(Orientation.place(oldLot, small.blueprint(), first.rotation(), placement)))
                .filter(at -> !covered.contains(at) && !level.getBlockState(at).isAir())
                .map(BlockPos::toShortString)
                .toList();
        int bedsAfter = beds(level, lot, medium.blueprint().height());
        long difference = service.upgradeCost(medium.blueprint(), small.blueprint()).values().stream().mapToLong(Long::longValue).sum();
        long whole = materials.costOf(medium.blueprint().bill()).values().stream().mapToLong(Long::longValue).sum();
        var lots = village.plan().lots();
        int standing = village.standing(IMPROVED_HOUSE);
        villages(helper).remove(village.id());

        helper.assertTrue(lot.building().equals(IMPROVED_HOUSE) && lots.equals(List.of(lot)) && standing == 1,
                "the improved house takes the old one's place in the plan: " + lots);
        helper.assertTrue(lot.origin().y() == oldLot.origin().y() && lot.overlaps(oldLot, 0)
                        && lot.width() * lot.depth() > oldLot.width() * oldLot.depth(),
                "the lot grows where the old one was: " + oldLot + " into " + lot);
        helper.assertTrue(wrong.isEmpty(), wrong.size() + " blocks of the new house are not as planned: "
                + wrong.stream().limit(6).toList());
        helper.assertTrue(leftovers.isEmpty(), "nothing of the old house is left outside the new one: "
                + leftovers.stream().limit(6).toList());
        helper.assertTrue(bedsBefore == 1 && bedsAfter == 2, "one bed before, two after: " + bedsBefore + ", " + bedsAfter);
        helper.assertTrue(paid == difference && paid < whole, "the village pays the difference only: paid " + paid
                + ", difference " + difference + ", a new one " + whole);
        helper.assertTrue(homesDuring == 9 && homesAfter < 9, "its people count as housed during the work only: "
                + homesDuring + ", then " + homesAfter);
        helper.succeed();
    }

    /**
     * A house the structure generator drew grows where it stands, twice: a town gives it a second
     * bed and stone walls, a city a second floor in brick with four beds. It is the same recipe
     * each time, so it keeps its lot, its door and the way it faces; nothing of what it was is
     * left where it no longer belongs.
     */
    static void aGeneratedHouseGrowsABedAndThenAFloorOnItsOwnLot(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(23, ROOF, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(23, 0, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        var level = helper.getLevel();
        var blueprints = new TemplateBlueprints(level.getServer());
        var content = ContentLoader.load(level.getServer().getResourceManager(), 2, problem -> { });
        var center = helper.absolutePos(new BlockPos(12, 1, 12));
        var village = Village.found(new VillageId(UUID.randomUUID()), VillageSite.at(SettlementScanner.position(center), Landscape.PLAINS),
                "Cresce em casa", level.getSeed(), level.getGameTime());
        village.raiseLevel(VillageLevel.VILLAGE);
        villages(helper).save(village);
        garrisoned(helper, village);
        for (var item : List.of("oak_log", "cobblestone", "coal", "white_wool", "glass", "sand", "wheat", "iron_ingot")) {
            village.stockpile().deposit(ResourceId.parse(item), 2_000);
        }
        var service = new ConstructionService(villages(helper), new LotPlanner(new LotPlanner.Settings(8, 3, 1, 2, 1)),
                content.materials(), new LevelItemGroups());
        var world = new LevelConstruction(level, blueprints);
        var works = level.getDataStorage().computeIfAbsent(WorksSavedData.TYPE);
        var terrain = new LevelTerrain(level);
        var improvedType = content.buildings().stream().filter(type -> type.id().equals(IMPROVED_HOUSE)).findFirst().orElseThrow();
        var tallType = content.buildings().stream().filter(type -> type.id().equals(TWO_STOREY_HOUSE)).findFirst().orElseThrow();
        // A house whose seed leaves room for the stairs it will get: not every one of this size does.
        var recipe = java.util.stream.LongStream.range(0, 200)
                .mapToObj(seed -> new StructureRecipe(HouseGenerator.TYPE, HouseGenerator.VERSION, 7, 10, "oak", seed))
                .filter(candidate -> Structures.emit(candidate.formed(2, 4).in("oak_brick")).isPresent())
                .findFirst().orElseThrow();

        var small = blueprints.find(blueprints.styles().dress(recipe.id(), village)).orElseThrow();
        var started = service.start(village, HOUSE, small.blueprint(), terrain);
        var first = village.construction().orElseThrow();
        var lot = first.lot();
        build(village, small.blueprint(), BuildOrder.steps(small.blueprint()), world);
        service.finish(village);
        works.finished(village.id(), lot, small.blueprint().id(), first.rotation());
        int bedsAsBuilt = beds(level, lot, small.blueprint().height());
        var wrongAsBuilt = wrong(level, lot, small, first.rotation());

        village.raiseLevel(VillageLevel.TOWN);
        var better = VillageDesigns.grown(village, improvedType, lot, small.blueprint().id());
        var medium = blueprints.find(blueprints.styles().dress(better.getFirst(), village)).orElseThrow();
        var improved = service.upgrade(village, lot, small.blueprint(), first.rotation(), IMPROVED_HOUSE, medium.blueprint(), terrain);
        if (started != ConstructionService.Outcome.STARTED || improved != ConstructionService.Outcome.STARTED) {
            villages(helper).remove(village.id());
            helper.fail("the house should start (" + started + ") and then be improved (" + improved + ")");
        }
        works.forget(village.id(), lot);
        var second = village.construction().orElseThrow();
        var secondLot = second.lot();
        var replaced = second.replaces().orElseThrow();
        build(village, medium.blueprint(), BuildOrder.upgrade(medium.blueprint(), secondLot, second.rotation(), small.blueprint(),
                replaced.lot(), replaced.rotation()), world.replacing(replaced));
        service.finish(village);
        works.finished(village.id(), secondLot, medium.blueprint().id(), second.rotation());
        int bedsImproved = beds(level, secondLot, medium.blueprint().height());
        var wrongImproved = wrong(level, secondLot, medium, second.rotation());

        village.raiseLevel(VillageLevel.CITY);
        var tallest = VillageDesigns.grown(village, tallType, secondLot, medium.blueprint().id());
        var tall = blueprints.find(blueprints.styles().dress(tallest.getFirst(), village)).orElseThrow();
        var raised = service.upgrade(village, secondLot, medium.blueprint(), second.rotation(), TWO_STOREY_HOUSE, tall.blueprint(),
                terrain);
        if (raised != ConstructionService.Outcome.STARTED) {
            villages(helper).remove(village.id());
            helper.fail("the improved house should get its second floor: " + raised);
        }
        works.forget(village.id(), secondLot);
        var third = village.construction().orElseThrow();
        var thirdLot = third.lot();
        var replacedAgain = third.replaces().orElseThrow();
        build(village, tall.blueprint(), BuildOrder.upgrade(tall.blueprint(), thirdLot, third.rotation(), medium.blueprint(),
                replacedAgain.lot(), replacedAgain.rotation()), world.replacing(replacedAgain));
        service.finish(village);
        int bedsTall = beds(level, thirdLot, tall.blueprint().height());
        var wrongTall = wrong(level, thirdLot, tall, third.rotation());
        var lots = village.plan().lots();
        villages(helper).remove(village.id());

        helper.assertTrue(StructureRecipe.read(Look.template(better.getFirst())).equals(Optional.of(recipe.formed(1, 2).in("oak_stone")))
                        && StructureRecipe.read(Look.template(tallest.getFirst())).equals(Optional.of(recipe.formed(2, 4).in("oak_brick"))),
                "the same recipe, grown: " + recipe.id() + " into " + better.getFirst() + " into " + tallest.getFirst());
        helper.assertTrue(same(lot, secondLot) && same(lot, thirdLot) && lots.equals(List.of(thirdLot))
                        && thirdLot.building().equals(TWO_STOREY_HOUSE),
                "it never leaves its lot: " + lot + ", " + secondLot + ", " + thirdLot);
        helper.assertTrue(second.rotation() == first.rotation() && third.rotation() == first.rotation(),
                "it keeps facing the way it did: " + first.rotation() + ", " + second.rotation() + ", " + third.rotation());
        helper.assertTrue(bedsAsBuilt == 1 && bedsImproved == 2 && bedsTall == 4,
                "one bed, then two, then four: " + bedsAsBuilt + ", " + bedsImproved + ", " + bedsTall);
        helper.assertTrue(wrongAsBuilt.isEmpty(), "the house is not as drawn: " + wrongAsBuilt.stream().limit(6).toList());
        helper.assertTrue(wrongImproved.isEmpty(), wrongImproved.size() + " blocks of the improved house are not as drawn: "
                + wrongImproved.stream().limit(6).toList());
        helper.assertTrue(wrongTall.isEmpty(), wrongTall.size() + " blocks of the two-storey house are not as drawn: "
                + wrongTall.stream().limit(6).toList());
        helper.succeed();
    }

    private static boolean same(Lot one, Lot other) {
        return one.origin().equals(other.origin()) && one.width() == other.width() && one.depth() == other.depth();
    }

    /** The blocks on the lot that are not what the blueprint puts there (what it keeps free must be free). */
    private static List<String> wrong(net.minecraft.server.level.ServerLevel level, Lot lot, TemplateBlueprints.Loaded loaded,
                                      int rotation) {
        var wrong = new ArrayList<String>();
        for (var placement : loaded.blueprint().placements()) {
            if (placement.state() == Placement.NO_STATE) {
                continue;
            }
            var at = pos(Orientation.place(lot, loaded.blueprint(), rotation, placement));
            // Turned as the house is: a door or a bed faces the way the lot's rotation took it.
            var wanted = com.devscafe.citymustgrow.common.building.LevelConstruction.turned(loaded.palette().get(placement.state()),
                    rotation);
            var found = level.getBlockState(at);
            // A step joins the steps beside it as the world places it (a roof's corner where its eaves
            // meet its verge): its shape is the world's, as with the repairs, which read the block only.
            boolean there = placement.kind() == Placement.Kind.AIR ? found.isAir() || found.canBeReplaced()
                    : found.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.STAIRS_SHAPE)
                            && wanted.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.STAIRS_SHAPE)
                    ? found.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.STAIRS_SHAPE,
                            wanted.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.STAIRS_SHAPE)).equals(wanted)
                    : found.equals(wanted);
            if (!there) {
                wrong.add(at.toShortString() + " wants " + wanted + " has " + found);
            }
        }
        return wrong;
    }

    /** Runs the village's work to its end with a builder standing on the lot. */
    private static void build(Village village, com.devscafe.citymustgrow.core.building.Blueprint blueprint, List<Placement> steps,
                              LevelConstruction world) {
        var construction = village.construction().orElseThrow();
        var body = new WorkerBody() {
            @Override
            public Position position() {
                return construction.lot().origin();
            }

            @Override
            public void walkTo(Position target) {
            }

            @Override
            public boolean isNear(Position target, double distance) {
                return true;
            }
        };
        var task = new BuilderTask(construction, blueprint, steps, world, body, () -> { }, () -> { });
        for (int i = 0; i < 100_000 && !task.finished(); i++) {
            task.step();
        }
    }

    /** Beds (their heads) standing on the lot, up to {@code height} above its ground. */
    private static int beds(net.minecraft.server.level.ServerLevel level, Lot lot, int height) {
        int beds = 0;
        for (var at : BlockPos.betweenClosed(new BlockPos(lot.origin().x(), lot.origin().y(), lot.origin().z()),
                new BlockPos(lot.maxX(), lot.origin().y() + height, lot.maxZ()))) {
            var state = level.getBlockState(at);
            if (state.is(BlockTags.BEDS) && state.getValue(BedBlock.PART) == BedPart.HEAD) {
                beds++;
            }
        }
        return beds;
    }

    private static long total(Village village) {
        return village.stockpile().snapshot().values().stream().mapToLong(Long::longValue).sum();
    }

    private static BlockPos pos(Position at) {
        return new BlockPos(at.x(), at.y(), at.z());
    }
}
