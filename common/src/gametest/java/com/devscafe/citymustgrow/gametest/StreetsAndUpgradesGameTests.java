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
import com.devscafe.citymustgrow.core.building.BuildOrder;
import com.devscafe.citymustgrow.core.building.BuilderTask;
import com.devscafe.citymustgrow.core.building.Orientation;
import com.devscafe.citymustgrow.core.building.Placement;
import com.devscafe.citymustgrow.core.planning.LotPlanner;
import com.devscafe.citymustgrow.core.planning.Terrain;
import com.devscafe.citymustgrow.core.rules.VillageWork;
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
    private static final ResourceId HOUSE = ResourceId.parse("citymustgrow:house");
    private static final ResourceId IMPROVED_HOUSE = ResourceId.parse("citymustgrow:improved_house");
    private static final ResourceId SMALL = ResourceId.parse("village/plains/houses/plains_small_house_1");
    private static final ResourceId MEDIUM = ResourceId.parse("village/plains/houses/plains_medium_house_2");
    /** The big arena: the ring, a dozen blocks round the hall, stays inside it. */
    private static final int BIG = 47;
    private static final int BIG_ROOF = 8;
    private static final int ROOF = 12;

    private StreetsAndUpgradesGameTests() {
    }

    /**
     * A village walks on beaten earth; a town paves its main street in gravel, block by block
     * from its stock, from the plaza out to its gates; a city lays cobbles over it. The street is
     * a way from then on: no lot is planned on it.
     */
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
        int gravel = pave(cartography, village, center);
        var laid = streets.blocks(village.id());
        boolean allGravel = laid.stream().allMatch(at -> level.getBlockState(pos(at)).is(Blocks.GRAVEL));
        boolean ways = laid.stream().allMatch(at -> new LevelTerrain(level).column(at.x(), at.z()).surface() == Terrain.Surface.WAY);
        // Out of the plaza, on one of the four lines through the center, the street runs.
        boolean onAnAxis = List.of(center.offset(0, -1, 6), center.offset(0, -1, -6), center.offset(6, -1, 0), center.offset(-6, -1, 0))
                .stream().anyMatch(at -> level.getBlockState(at).is(Blocks.GRAVEL));
        boolean plazaLeft = !level.getBlockState(center.offset(0, -1, 3)).is(Blocks.GRAVEL);
        long stone = village.stockpile().amount(COBBLESTONE);
        int leftForATown = cartography.streetsMissing(village);

        village.raiseLevel(VillageLevel.CITY);
        int toCobble = cartography.streetsMissing(village);
        int cobbles = pave(cartography, village, center);
        boolean allCobbled = laid.stream().allMatch(at -> level.getBlockState(pos(at)).is(Blocks.COBBLESTONE)
                || level.getBlockState(pos(at)).is(Blocks.ANDESITE));
        int leftForACity = cartography.streetsMissing(village);
        villages(helper).remove(village.id());

        helper.assertTrue(planned >= 12, "a town has a main street to pave, planned " + planned);
        helper.assertTrue(unasked, "the cartographer paves only while a need asks for the street");
        helper.assertTrue(gravel == planned && laid.size() == gravel, "every block planned is paved and remembered: planned "
                + planned + ", paved " + gravel + ", remembered " + laid.size());
        helper.assertTrue(allGravel, "a town's street is gravel");
        helper.assertTrue(ways, "the street is a way: no lot is planned on it");
        helper.assertTrue(onAnAxis && plazaLeft, "the street runs from the plaza's edge towards a gate, the plaza left as it is");
        helper.assertTrue(stone == 2_000 - gravel, "each block is paid from the stock, left " + stone);
        helper.assertTrue(leftForATown == 0, "nothing left to pave for a town, " + leftForATown);
        helper.assertTrue(toCobble == gravel && cobbles == gravel && allCobbled && leftForACity == 0,
                "a city cobbles the whole street: " + toCobble + " to cobble, " + cobbles + " cobbled, " + leftForACity + " left");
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
