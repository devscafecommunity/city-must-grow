package com.devscafe.citymustgrow.gametest;

import com.devscafe.citymustgrow.core.structure.HouseGenerator;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.garrisoned;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.building.LevelConstruction;
import com.devscafe.citymustgrow.common.building.LevelGrowth;
import com.devscafe.citymustgrow.common.building.LevelItemGroups;
import com.devscafe.citymustgrow.common.building.TemplateBlueprints;
import com.devscafe.citymustgrow.common.building.WorksSavedData;
import com.devscafe.citymustgrow.common.content.ContentLoader;
import com.devscafe.citymustgrow.common.info.VillageInfo;
import com.devscafe.citymustgrow.common.planning.LevelTerrain;
import com.devscafe.citymustgrow.common.work.LevelCartography;
import com.devscafe.citymustgrow.common.work.PhysicalWork;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.app.ConstructionService;
import com.devscafe.citymustgrow.core.app.ConstructionService.Outcome;
import com.devscafe.citymustgrow.core.app.VillageProgress;
import com.devscafe.citymustgrow.core.building.BuildOrder;
import com.devscafe.citymustgrow.core.building.BuilderTask;
import com.devscafe.citymustgrow.core.building.Orientation;
import com.devscafe.citymustgrow.core.building.Placement;
import com.devscafe.citymustgrow.core.network.Link;
import com.devscafe.citymustgrow.core.network.Road;
import com.devscafe.citymustgrow.core.network.RoadPoint;
import com.devscafe.citymustgrow.core.planning.LotPlanner;
import com.devscafe.citymustgrow.core.planning.Terrain;
import com.devscafe.citymustgrow.core.village.Construction;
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
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;

/**
 * Village progression, step 7: two small houses are joined into a large one, a city takes down
 * the house in its main street's way, and the first of a line to become a capital is crowned.
 */
final class DemolitionAndKingdomGameTests {

    private static final ResourceId HOUSE = ResourceId.parse("citymustgrow:house");
    private static final ResourceId IMPROVED_HOUSE = ResourceId.parse("citymustgrow:improved_house");
    private static final ResourceId FARM = ResourceId.parse("citymustgrow:farm");
    /** Generated houses the playtests built (their sizes and seeds, today's version): 6 by 5 and 7 by 7, a floor and a bed each. */
    private static final ResourceId SMALL = house("7x7/1f1b/oak/a6a3f334e01d8d7f");
    private static final ResourceId SQUARE = house("7x7/1f1b/oak/21aed04d8a0481bf");
    /** The same house as {@link #SMALL}, grown to 15 long with two beds. */
    private static final ResourceId LONG = house("15x7/1f2b/oak/a6a3f334e01d8d7f");
    private static final int ROOF = 12;
    private static final int BIG = 47;
    private static final int BIG_ROOF = 8;

    private DemolitionAndKingdomGameTests() {
    }

    /** A generated house of the generator's own version: the recipes of an older one draw nothing any more. */
    private static ResourceId house(String recipe) {
        return ResourceId.parse("citymustgrow:generated/house/v" + HouseGenerator.VERSION + "/" + recipe);
    }

    /**
     * Two houses side by side, the first with nowhere else to grow: the village joins them into
     * one long house. The neighbour comes down with the old house, its ground under the new one;
     * where it reached past the new house the ground is made good; nothing is joined while
     * whoever lives in the neighbour has no other bed.
     */
    static void twoSmallHousesAreJoinedIntoALargeOne(GameTestHelper helper) {
        clear(helper, 23, ROOF);
        var level = helper.getLevel();
        var blueprints = new TemplateBlueprints(level.getServer());
        var small = blueprints.find(SMALL).orElseThrow();
        var grown = blueprints.find(LONG).orElseThrow();
        var materials = ContentLoader.load(level.getServer().getResourceManager(), 2, problem -> { }).materials();
        var center = helper.absolutePos(new BlockPos(11, 1, 20));
        var village = Village.found(new VillageId(UUID.randomUUID()), VillageSite.at(SettlementScanner.position(center), Landscape.PLAINS),
                "Junta Casas", level.getSeed(), level.getGameTime());
        villages(helper).save(village);
        garrisoned(helper, village);
        for (var item : List.of("oak_log", "cobblestone", "coal", "white_wool", "glass", "sand", "wheat", "iron_ingot")) {
            village.stockpile().deposit(ResourceId.parse(item), 2_000);
        }
        var service = new ConstructionService(villages(helper), new LotPlanner(new LotPlanner.Settings(16, 3, 2, 2, 1)), materials,
                new LevelItemGroups());
        var world = new LevelConstruction(level, blueprints);
        var terrain = new LevelTerrain(level);
        // Two houses with a path's width between them, and a fence round the first one's other sides: it can only grow east.
        var first = lot(helper, HOUSE, 4, 8, 10, 14);
        var second = lot(helper, HOUSE, 13, 8, 19, 14);
        for (int z = 7; z <= 15; z++) {
            helper.setBlock(new BlockPos(3, 1, z), Blocks.COBBLESTONE_WALL);
        }
        for (int x = 4; x <= 10; x++) {
            helper.setBlock(new BlockPos(x, 1, 7), Blocks.COBBLESTONE_WALL);
            helper.setBlock(new BlockPos(x, 1, 15), Blocks.COBBLESTONE_WALL);
        }
        int firstTurn = raise(level, village, first, small, world);
        int secondTurn = raise(level, village, second, small, world);
        var old = new BuildOrder.Standing(small.blueprint(), first, firstTurn);
        var neighbour = new BuildOrder.Standing(small.blueprint(), second, secondTurn);
        int bedsBefore = beds(level, first, small.blueprint().height()) + beds(level, second, small.blueprint().height());

        var alone = service.upgrade(village, first, small.blueprint(), firstTurn, IMPROVED_HOUSE, grown.blueprint(), terrain);
        village.updateHomes(village.population());
        var unhoused = service.join(village, old, neighbour, IMPROVED_HOUSE, grown.blueprint(), terrain);
        village.updateHomes(village.population() + 1);
        var outcome = service.join(village, old, neighbour, IMPROVED_HOUSE, grown.blueprint(), terrain);
        if (alone != Outcome.NO_ROOM || unhoused != Outcome.NO_ROOM || outcome != Outcome.STARTED) {
            villages(helper).remove(village.id());
            clear(helper, 23, ROOF);
            helper.fail("alone the house has no room (" + alone + "), nor with nobody housed (" + unhoused
                    + "), and then the two are joined (" + outcome + ")");
        }
        var site = village.construction().orElseThrow();
        var lot = site.lot();
        var lots = village.plan().lots();
        build(site, grown.blueprint(), PhysicalWork.stepsOf(site, grown, blueprints), PhysicalWork.worldOf(site, world));
        service.finish(village);

        var wrong = wrong(level, lot, grown, site.rotation());
        // What the neighbour was made of, wherever the new house does not stand, is gone; its floor is ground again.
        var covered = new java.util.HashSet<BlockPos>();
        grown.blueprint().placements().forEach(placement -> covered.add(pos(Orientation.place(lot, grown.blueprint(), site.rotation(), placement))));
        var leftovers = new ArrayList<String>();
        var pits = new ArrayList<String>();
        for (var placement : small.blueprint().placements()) {
            var at = pos(Orientation.place(second, small.blueprint(), secondTurn, placement));
            if (!placement.kind().builds() || covered.contains(at)) {
                continue;
            }
            var found = level.getBlockState(at);
            if (placement.y() == 0) {
                if (!found.is(BlockTags.DIRT)) {
                    pits.add(at.toShortString() + " " + found.getBlock());
                }
            } else if (!found.isAir()) {
                leftovers.add(at.toShortString() + " " + found.getBlock());
            }
        }
        int bedsAfter = beds(level, lot, grown.blueprint().height());
        boolean absorbed = site.absorbs().equals(List.of(new Construction.Replaced(second, SMALL, secondTurn)));
        villages(helper).remove(village.id());
        clear(helper, 23, ROOF);

        helper.assertTrue(lots.equals(List.of(lot)) && lot.building().equals(IMPROVED_HOUSE) && lot.overlaps(first, 0)
                && lot.overlaps(second, 0), "one lot where there were two: " + lots);
        helper.assertTrue(absorbed, "the work knows the neighbour it takes down: " + site.absorbs());
        helper.assertTrue(wrong.isEmpty(), wrong.size() + " blocks of the long house are not as planned: " + wrong.stream().limit(6).toList());
        helper.assertTrue(leftovers.isEmpty() && pits.isEmpty(), "nothing of the neighbour is left outside the new house ("
                + leftovers.stream().limit(6).toList() + ") and its floor is ground again (" + pits.stream().limit(6).toList() + ")");
        helper.assertTrue(bedsBefore == 2 && bedsAfter == 2, "a bed in each house before, two in the long one: " + bedsBefore
                + ", " + bedsAfter);
        helper.succeed();
    }

    /**
     * A city's square is shut in by its own buildings, and one house the city built stands where
     * the main street would run out to the gates: with nothing else to start, the city takes the
     * house down, its material goes back to the stock, and the street is trodden over the
     * ground it left, so nothing is built there again.
     */
    static void aCityTakesDownTheHouseInItsStreetsWay(GameTestHelper helper) {
        clear(helper, BIG, BIG_ROOF);
        var level = helper.getLevel();
        var blueprints = new TemplateBlueprints(level.getServer());
        var house = blueprints.find(SQUARE).orElseThrow();
        var content = ContentLoader.load(level.getServer().getResourceManager(), 2, problem -> { });
        var center = helper.absolutePos(new BlockPos(24, 1, 24));
        var village = Village.found(new VillageId(UUID.randomUUID()), VillageSite.at(SettlementScanner.position(center), Landscape.PLAINS),
                "Abre Rua", level.getSeed(), level.getGameTime());
        villages(helper).save(village);
        garrisoned(helper, village);
        village.plan().add(lot(helper, VillageLevel.TOWN_HALL, 23, 23, 25, 25));
        // Fields all round the square, and one house among them: no way out to any gate but where the house stands.
        village.plan().add(lot(helper, FARM, 14, 14, 34, 16));
        village.plan().add(lot(helper, FARM, 14, 17, 16, 31));
        village.plan().add(lot(helper, FARM, 32, 17, 34, 31));
        village.plan().add(lot(helper, FARM, 14, 32, 20, 38));
        var inTheWay = lot(helper, HOUSE, 21, 32, 27, 38);
        village.plan().add(lot(helper, FARM, 28, 32, 34, 38));
        var world = new LevelConstruction(level, blueprints);
        int turn = raise(level, village, inTheWay, house, world);
        village.raiseLevel(VillageLevel.CITY);
        var service = new ConstructionService(villages(helper), new LotPlanner(LotPlanner.Settings.defaults()), content.materials(),
                new LevelItemGroups());
        var cartography = new LevelCartography(level);
        var growth = new LevelGrowth(level, villages(helper), blueprints, () -> content, new LotPlanner(LotPlanner.Settings.defaults()))
                .openingStreets(cartography::inTheStreetsWay);
        var works = level.getDataStorage().computeIfAbsent(WorksSavedData.TYPE);

        var seen = cartography.inTheStreetsWay(village, List.of(inTheWay));
        // Whoever lives there has no other bed: the house stays.
        village.updateHomes(village.population());
        growth.decide(village);
        boolean stayed = village.construction().isEmpty();
        village.updateHomes(village.population() + 1);
        growth.decide(village);
        boolean notAgainToday = village.construction().isEmpty();
        var tomorrow = new LevelGrowth(level, villages(helper), blueprints, () -> content, new LotPlanner(LotPlanner.Settings.defaults()))
                .openingStreets(cartography::inTheStreetsWay);
        tomorrow.decide(village);
        var site = village.construction();
        if (seen.isEmpty() || !seen.get().equals(inTheWay) || site.filter(Construction::demolition).isEmpty()) {
            villages(helper).remove(village.id());
            works.forget(village.id(), inTheWay);
            clear(helper, BIG, BIG_ROOF);
            helper.fail("the house at " + inTheWay + " is in the street's way (seen " + seen + ") and the city takes it down (work "
                    + site.map(Construction::state) + ")");
        }
        boolean forgotten = works.of(village.id()).stream().noneMatch(work -> work.lot().equals(inTheWay));
        build(site.get(), house.blueprint(), PhysicalWork.stepsOf(site.get(), house, blueprints), PhysicalWork.worldOf(site.get(), world));
        var back = service.demolished(village, house.blueprint());
        int trodden = cartography.openStreetOver(village, inTheWay);

        var left = new ArrayList<String>();
        for (var placement : house.blueprint().placements()) {
            var at = pos(Orientation.place(inTheWay, house.blueprint(), turn, placement));
            var found = level.getBlockState(at);
            boolean good = !placement.kind().builds() || (placement.y() == 0 ? found.is(BlockTags.DIRT) || found.is(Blocks.DIRT_PATH) : found.isAir());
            if (!good) {
                left.add(at.toShortString() + " " + found.getBlock());
            }
        }
        var terrain = new LevelTerrain(level);
        int ways = 0;
        for (int x = inTheWay.origin().x(); x <= inTheWay.maxX(); x++) {
            for (int z = inTheWay.origin().z(); z <= inTheWay.maxZ(); z++) {
                if (terrain.column(x, z).surface() == Terrain.Surface.WAY) {
                    ways++;
                }
            }
        }
        var lots = village.plan().lots();
        var stock = village.stockpile().snapshot();
        var after = cartography.inTheStreetsWay(village, List.of(inTheWay));
        villages(helper).remove(village.id());
        clear(helper, BIG, BIG_ROOF);

        helper.assertTrue(stayed && notAgainToday, "the house stays while nobody could be housed (" + stayed
                + "), and the city looks again only the next day (" + notAgainToday + ")");
        helper.assertTrue(forgotten, "a house coming down is not repaired");
        helper.assertTrue(left.isEmpty(), "nothing of the house is left and its ground is whole: " + left.stream().limit(6).toList());
        helper.assertTrue(!lots.contains(inTheWay) && village.construction().isEmpty(), "its lot is free ground again: " + lots);
        // The city held no wood to say which it keeps: it goes back as the logs the house itself was made of.
        helper.assertTrue(back.keySet().stream().anyMatch(item -> item.path().endsWith("_log"))
                && back.entrySet().stream().allMatch(entry -> stock.getOrDefault(entry.getKey(), 0L).equals(entry.getValue())),
                "its material goes back to the stock: " + back + ", stock " + stock);
        helper.assertTrue(trodden >= 7 && ways == trodden, "the street is trodden across the ground it left, a way from then on: "
                + trodden + " trodden, " + ways + " ways");
        helper.assertTrue(after.isEmpty(), "nothing is in the street's way any more: " + after);
        helper.succeed();
    }

    /**
     * Fourth playtest: a manor between a river and a house had no room to grow into a castle, so
     * the castle was built on a lot of its own. Of the two halls, the old one comes down the next
     * time the village decides, before anything new is begun (not while whoever sleeps in it has
     * no other bed), and nothing of it is repaired any more.
     */
    static void anOldHallComesDownOnceItsSuccessorStandsElsewhere(GameTestHelper helper) {
        clear(helper, BIG, BIG_ROOF);
        var level = helper.getLevel();
        var blueprints = new TemplateBlueprints(level.getServer());
        var hall = blueprints.find(SQUARE).orElseThrow();
        var content = ContentLoader.load(level.getServer().getResourceManager(), 2, problem -> { });
        var center = helper.absolutePos(new BlockPos(24, 1, 24));
        var village = Village.found(new VillageId(UUID.randomUUID()), VillageSite.at(SettlementScanner.position(center), Landscape.PLAINS),
                "Duas Sedes", level.getSeed(), level.getGameTime());
        villages(helper).save(village);
        garrisoned(helper, village);
        var world = new LevelConstruction(level, blueprints);
        var old = lot(helper, ResourceId.parse("citymustgrow:manor"), 21, 21, 27, 27);
        raise(level, village, old, hall, world);
        village.plan().add(lot(helper, ResourceId.parse("citymustgrow:castle"), 4, 4, 14, 14));
        var growth = new LevelGrowth(level, villages(helper), blueprints, () -> content, new LotPlanner(LotPlanner.Settings.defaults()));
        var works = level.getDataStorage().computeIfAbsent(WorksSavedData.TYPE);

        village.updateHomes(village.population());
        growth.decide(village);
        boolean stayed = village.construction().filter(Construction::demolition).isEmpty();
        village.updateHomes(village.population() + 1);
        var attempts = growth.decide(village);
        var site = village.construction().filter(Construction::demolition);
        boolean forgotten = works.of(village.id()).stream().noneMatch(work -> work.lot().equals(old));
        villages(helper).remove(village.id());
        works.forget(village.id(), old);
        clear(helper, BIG, BIG_ROOF);

        helper.assertTrue(stayed, "the old hall stays while whoever sleeps in it has no other bed");
        helper.assertTrue(site.isPresent() && site.get().lot().equals(old) && attempts.isEmpty(),
                "the old manor comes down before anything new is begun: " + village.construction() + ", " + attempts);
        helper.assertTrue(forgotten, "an old hall coming down is not repaired");
        helper.succeed();
    }

    /**
     * A city needs to look out to become a capital: two villages it founded or is joined to by
     * road. The first village of a line to become a capital is crowned, and the lectern of every
     * village of the line says whose kingdom it is of.
     */
    static void aCapitalIsCrownedAndItsLineIsOfItsKingdom(GameTestHelper helper) {
        var level = helper.getLevel();
        var dimension = CityMustGrow.running().orElseThrow().runtime().orElseThrow().dimension(level.dimension()).orElseThrow();
        var network = dimension.network().network();
        var mother = found(helper, "Mãe do Reino", 4);
        var colony = found(helper, "Filha do Reino", 12);
        var stranger = found(helper, "Vizinha do Reino", 20);
        network.colonies().enroll(mother.id());
        network.colonies().adopt(colony.id(), mother.id());
        mother.raiseLevel(VillageLevel.CITY);
        var road = new Road(List.of(new RoadPoint(0, 0), new RoadPoint(8, 8)));

        var alone = allies(dimension.growth().goals(mother));
        long colonies = alone.stream().mapToLong(goal -> (long) goal.have()).sum();
        network.addRoad(Link.between(mother.id(), colony.id()), road);
        network.addRoad(Link.between(mother.id(), stranger.id()), road);
        var joined = allies(dimension.growth().goals(mother));

        dimension.crown(mother);
        boolean tooSoon = network.colonies().capitalOf(mother.id()).isEmpty();
        mother.raiseLevel(VillageLevel.CAPITAL);
        dimension.crown(mother);
        var seat = VillageInfo.book(dimension, mother, level.getGameTime()).kingdom();
        var subject = VillageInfo.book(dimension, colony, level.getGameTime()).kingdom();
        var outsider = VillageInfo.book(dimension, stranger, level.getGameTime()).kingdom();
        var crowned = mother.life().chronicle().entries().stream().anyMatch(entry -> entry.key().equals(VillageProgress.CROWNED));
        var told = colony.life().chronicle().entries().stream().anyMatch(entry -> entry.key().equals(VillageProgress.JOINED_KINGDOM));
        for (var village : List.of(mother, colony, stranger)) {
            dimension.network().forget(village.id());
            villages(helper).remove(village.id());
        }
        boolean uncrowned = network.colonies().capitalOf(mother.id()).isEmpty();

        helper.assertTrue(alone.size() == 1 && colonies == 1 && !alone.getFirst().met(), "a city with one colony still lacks a"
                + " village to look out to: " + alone);
        helper.assertTrue(joined.size() == 1 && joined.getFirst().have() == 2 && joined.getFirst().met(), "its colony and the"
                + " village a road joins it to are two, the colony counted once: " + joined);
        helper.assertTrue(tooSoon, "a city is no capital yet");
        helper.assertTrue(seat.exists() && seat.seat() && seat.villages() == 2 && seat.capital().equals(mother.name()),
                "the capital's lectern says it is the seat of a kingdom of two: " + seat);
        helper.assertTrue(subject.exists() && !subject.seat() && subject.capital().equals(mother.name()),
                "its colony's lectern says whose kingdom it is of: " + subject);
        helper.assertTrue(!outsider.exists(), "a village of another line is of no kingdom: " + outsider);
        helper.assertTrue(crowned && told, "both write it in their chronicle: " + crowned + ", " + told);
        helper.assertTrue(uncrowned, "a kingdom goes with its capital");
        helper.succeed();
    }

    private static List<VillageProgress.Goal> allies(List<VillageProgress.Goal> goals) {
        return goals.stream().filter(goal -> goal.metric().equals(VillageProgress.ALLIES)).toList();
    }

    private static Village found(GameTestHelper helper, String name, int x) {
        var level = helper.getLevel();
        var village = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(new BlockPos(x, 1, 12))), Landscape.PLAINS), name,
                level.getSeed(), level.getGameTime());
        villages(helper).save(village);
        garrisoned(helper, village);
        return village;
    }

    /** Grass at the plot's floor and nothing above it, up to {@code roof}. */
    private static void clear(GameTestHelper helper, int side, int roof) {
        BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(side, roof, side))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(side, 0, side))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
    }

    /** The lot over the plot's columns from {@code (x0, z0)} to {@code (x1, z1)}, wherever the plot is turned. */
    private static Lot lot(GameTestHelper helper, ResourceId building, int x0, int z0, int x1, int z1) {
        var one = helper.absolutePos(new BlockPos(x0, 0, z0));
        var other = helper.absolutePos(new BlockPos(x1, 0, z1));
        return new Lot(building, new Position(Math.min(one.getX(), other.getX()), one.getY(), Math.min(one.getZ(), other.getZ())),
                Math.abs(one.getX() - other.getX()) + 1, Math.abs(one.getZ() - other.getZ()) + 1);
    }

    /** Raises {@code loaded} on {@code lot}, facing the village's center, as the village's own work; how it was turned. */
    private static int raise(ServerLevel level, Village village, Lot lot, TemplateBlueprints.Loaded loaded, LevelConstruction world) {
        if (!village.plan().lots().contains(lot)) {
            village.plan().add(lot);
        }
        int rotation = Orientation.facingCenter(loaded.blueprint(), lot, village.site().center());
        village.startConstruction(new Construction(lot, loaded.blueprint().id(), rotation));
        build(village.construction().orElseThrow(), loaded.blueprint(), BuildOrder.steps(loaded.blueprint()), world);
        village.finishConstruction();
        level.getDataStorage().computeIfAbsent(WorksSavedData.TYPE).finished(village.id(), lot, loaded.blueprint().id(), rotation);
        return rotation;
    }

    /** Runs a work to its end with a builder standing on the lot. */
    private static void build(Construction construction, com.devscafe.citymustgrow.core.building.Blueprint blueprint,
                              List<Placement> steps, LevelConstruction world) {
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

    /** The blocks on the lot that are not what the blueprint puts there (what it keeps free must be free). */
    private static List<String> wrong(ServerLevel level, Lot lot, TemplateBlueprints.Loaded loaded, int rotation) {
        var wrong = new ArrayList<String>();
        for (var placement : loaded.blueprint().placements()) {
            if (placement.state() == Placement.NO_STATE) {
                continue;
            }
            var at = pos(Orientation.place(lot, loaded.blueprint(), rotation, placement));
            var wanted = loaded.palette().get(placement.state());
            var found = level.getBlockState(at);
            boolean there = placement.kind() == Placement.Kind.AIR ? found.isAir() || found.canBeReplaced() : found.is(wanted.getBlock());
            if (!there) {
                wrong.add(at.toShortString() + " wants " + wanted.getBlock() + " has " + found.getBlock());
            }
        }
        return wrong;
    }

    /** Beds (their heads) standing on the lot, up to {@code height} above its ground. */
    private static int beds(ServerLevel level, Lot lot, int height) {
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

    private static BlockPos pos(Position at) {
        return new BlockPos(at.x(), at.y(), at.z());
    }
}
