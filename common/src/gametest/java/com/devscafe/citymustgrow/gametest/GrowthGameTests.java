package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.executeAt;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.actor.Personas;
import com.devscafe.citymustgrow.common.building.LevelFastGrowth;
import com.devscafe.citymustgrow.common.building.LevelGrowth;
import com.devscafe.citymustgrow.common.building.TemplateBlueprints;
import com.devscafe.citymustgrow.common.content.ContentLoader;
import com.devscafe.citymustgrow.common.content.WorldContent;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.app.ConstructionService.Outcome;
import com.devscafe.citymustgrow.core.app.FastGrowth;
import com.devscafe.citymustgrow.core.building.BuildingType;
import com.devscafe.citymustgrow.core.economy.MaterialKey;
import com.devscafe.citymustgrow.core.planning.LotPlanner;
import com.devscafe.citymustgrow.core.village.Construction;
import com.devscafe.citymustgrow.core.structure.Palettes;
import com.devscafe.citymustgrow.core.structure.StructureRecipe;
import com.devscafe.citymustgrow.core.structure.Structures;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;

/**
 * Villages decide what to build from the shipped building types: a crowded desert village raises a
 * desert house and gains its bed, a settled one builds nothing, and every shipped template is
 * buildable at a fair price. What is open to a village depends on its level: a hamlet rises to a
 * village and then to a town by the shipped levels.
 *
 * <p>The two village tests run in their own environment ({@code citymustgrow:isolated}), so in a
 * batch of their own: a village living for a whole construction would otherwise sit within
 * {@code SettlementDetector.MIN_SPACING} of the detection test's bell and stop it founding a village.
 */
final class GrowthGameTests {

    private static final BlockPos CENTER = new BlockPos(12, 1, 12);
    /** The barrier roof sits right above the 12-high build_area structure. */
    private static final int ROOF = 12;
    /** Small radius so the lot stays inside the 24x24 test area. */
    private static final LotPlanner.Settings SETTINGS = new LotPlanner.Settings(8, 3, 1, 2, 1);
    /** More villagers than any neighbouring test has beds: the village always lacks free beds. */
    private static final int CROWD = 50;
    private static final ResourceId HOUSE = ResourceId.parse("citymustgrow:house");
    private static final ResourceId FARM = ResourceId.parse("citymustgrow:farm");
    private static final ResourceId STOREHOUSE = ResourceId.parse("citymustgrow:storehouse");
    private static final ResourceId BUILDERS_WORKSHOP = ResourceId.parse("citymustgrow:builders_workshop");
    private static final ResourceId WELL = ResourceId.parse("citymustgrow:well");
    /** Lots far outside the test area, only to satisfy a building-count condition: never built. */
    private static final Position ELSEWHERE_1 = new Position(10_000, 1, 10_000);
    private static final Position ELSEWHERE_2 = new Position(10_100, 1, 10_100);
    private static final MaterialKey LOGS = MaterialKey.parse("#minecraft:logs");
    private static final MaterialKey COBBLESTONE = MaterialKey.parse("minecraft:cobblestone");
    /** Raw materials (logs + cobblestone) any shipped house must cost, whatever its style. */
    private static final long CHEAPEST_HOUSE = 50;
    private static final long DEAREST_HOUSE = 180;
    /** Cobblestone enough for any house the desert draws for itself (all stone, floor and roof too), and not for its hall. */
    private static final int DESERT_HOUSE = 320;
    private static final int MAX_FOOTPRINT = 9;
    private static final int MAX_HEIGHT = 10;
    /** The town hall is the village's one landmark: a bigger temple or library is fine. */
    private static final ResourceId TOWN_HALL = ResourceId.parse("citymustgrow:town_hall");
    private static final int MAX_HALL_FOOTPRINT = 13;
    private static final int MAX_HALL_HEIGHT = 14;
    /** What a building grows into where it stands may be bigger than anything raised on new land. */
    private static final int MAX_IMPROVED_FOOTPRINT = 13;
    private static final int MAX_IMPROVED_HEIGHT = 11;

    private GrowthGameTests() {
    }

    /**
     * Sixth playtest: deciding what to build took 10 to 40 ms against a budget of 8, much of it the
     * structure generator drawing the same houses over again (what each answer costs, what the
     * village would raise). A village that decides again, nothing having changed, draws nothing.
     */
    static void aVillageDecidingAgainDrawsNothingNew(GameTestHelper helper) {
        prepareGround(helper);
        var village = foundVillage(helper, Landscape.PLAINS, "Decide Outra Vez Teste");
        village.growPopulation(CROWD);
        var growth = growth(helper);
        growth.countHomes(village);

        var first = growth.decide(village);
        long drawn = Structures.generated();
        var again = growth.decide(village);
        long drawnAgain = Structures.generated() - drawn;

        villages(helper).remove(village.id());
        helper.assertTrue(village.construction().isEmpty() && !first.isEmpty(), "with an empty stock the village weighs"
                + " its needs and starts nothing, got " + first);
        helper.assertTrue(!again.isEmpty(), "the village weighs its needs again, got " + again);
        helper.assertTrue(drawnAgain == 0, "deciding again should draw no structure, drew " + drawnAgain);
        helper.succeed();
    }

    static void aCrowdedVillageBuildsAHouseOfItsStyle(GameTestHelper helper) {
        prepareGround(helper);
        var village = foundVillage(helper, Landscape.DESERT, "Cresce Teste");
        village.growPopulation(CROWD);
        village.stockpile().deposit(ResourceId.parse("cobblestone"), DESERT_HOUSE);
        village.stockpile().deposit(ResourceId.parse("oak_log"), 10);
        village.stockpile().deposit(ResourceId.parse("coal"), 4);
        var growth = growth(helper);
        growth.countHomes(village);
        int before = village.homes();

        var attempts = growth.decide(village);

        // The town hall comes first but this village cannot afford it yet: the house is what starts,
        // drawn for this village in what the desert builds with, as a town builds it.
        var started = attempts.stream().filter(attempt -> attempt.outcome() == Outcome.STARTED).findFirst();
        boolean desertHouse = started.isPresent() && started.get().building().equals(HOUSE)
                && StructureRecipe.read(started.get().template())
                        .filter(recipe -> recipe.palette().equals("sandstone_stone")).isPresent();
        if (!desertHouse) {
            villages(helper).remove(village.id()); // a leftover village would shadow detection tests
        }
        helper.assertTrue(desertHouse, "a desert house should start, got " + attempts);
        var builder = GameTestSupport.townsfolk(helper, CENTER.east());
        helper.succeedWhen(() -> {
            helper.assertTrue(village.construction().isEmpty(), "the house should be finished");
            growth.countHomes(village);
            helper.assertTrue(village.homes() > before, "the new bed should count: homes " + before + " -> "
                    + village.homes());
            villages(helper).remove(village.id());
            builder.discard();
        });
    }

    /**
     * Debug fast growth: a crowded village with an empty stock gets the bill of its building in its
     * stock and starts building at once, with no council to wait for; what it paid is put back.
     */
    static void fastGrowthSuppliesAnEmptyVillageAndStartsABuilding(GameTestHelper helper) {
        prepareGround(helper);
        var village = foundVillage(helper, Landscape.DESERT, "Rapido Teste");
        village.growPopulation(CROWD);
        var growth = growth(helper);
        growth.countHomes(village);
        var fast = new LevelFastGrowth(helper.getLevel(), villages(helper), growth, () -> shippedContent(helper),
                new Personas());

        fast.grow(village);
        boolean building = village.construction().isPresent();
        // The building was paid at once: the next step puts back what it used.
        fast.grow(village);

        var stock = village.stockpile();
        boolean kit = FastGrowth.WORKS_KIT.stream().allMatch(item -> stock.amount(item) > 0);
        villages(helper).remove(village.id());
        helper.assertTrue(building, "a building should start at once, got " + growth.lastDecision(village.id()));
        helper.assertTrue(kit, "the works kit should be in stock, got " + stock.snapshot());
        helper.assertTrue(fast.started() == 1 && fast.supplied() > 0,
                "started " + fast.started() + ", supplied " + fast.supplied());
        helper.succeed();
    }

    static void aSettledVillageBuildsAStorehouseOnceFedAndHoused(GameTestHelper helper) {
        prepareGround(helper);
        var village = foundVillage(helper, Landscape.PLAINS, "Armazem Teste");
        village.growPopulation(4);
        placeBed(helper, new BlockPos(4, 1, 4));
        placeBed(helper, new BlockPos(7, 1, 4));
        placeBed(helper, new BlockPos(4, 1, 7));
        village.stockpile().deposit(ResourceId.parse("oak_log"), 200);
        village.stockpile().deposit(ResourceId.parse("cobblestone"), 200);
        village.stockpile().deposit(ResourceId.parse("coal"), 20);
        village.stockpile().deposit(ResourceId.parse("bread"), 40);
        village.plan().add(new Lot(FARM, ELSEWHERE_1, 1, 1)); // already has a farm: no farm need
        var growth = growth(helper);
        var builder = GameTestSupport.townsfolk(helper, CENTER.east());

        // Bed POIs are registered a tick after the blocks; count homes once they have settled.
        helper.runAfterDelay(2, () -> {
            growth.countHomes(village);
            var attempts = growth.decide(village);
            boolean builtStorehouse = !attempts.isEmpty() && attempts.getFirst().building().equals(STOREHOUSE)
                    && attempts.getFirst().outcome() == Outcome.STARTED;
            helper.assertTrue(builtStorehouse, "a storehouse should start, got " + attempts);
        });

        helper.succeedWhen(() -> {
            helper.assertTrue(village.construction().isEmpty(), "the storehouse should finish");
            villages(helper).remove(village.id());
            builder.discard();
        });
    }

    /** With a storehouse already built, a bigger village's next unmet need is the well. */
    static void aPopulousVillageBuildsAWellOnceStorehouseIsSecure(GameTestHelper helper) {
        prepareGround(helper);
        var village = foundVillage(helper, Landscape.PLAINS, "Poco Teste");
        village.growPopulation(6);
        placeBed(helper, new BlockPos(4, 1, 4));
        placeBed(helper, new BlockPos(7, 1, 4));
        placeBed(helper, new BlockPos(4, 1, 7));
        placeBed(helper, new BlockPos(7, 1, 7));
        village.stockpile().deposit(ResourceId.parse("oak_log"), 200);
        village.stockpile().deposit(ResourceId.parse("cobblestone"), 200);
        village.stockpile().deposit(ResourceId.parse("coal"), 20);
        village.stockpile().deposit(ResourceId.parse("bread"), 60);
        village.plan().add(new Lot(FARM, ELSEWHERE_1, 1, 1));
        village.plan().add(new Lot(STOREHOUSE, ELSEWHERE_2, 1, 1));
        var growth = growth(helper);
        var builder = GameTestSupport.townsfolk(helper, CENTER.east());

        helper.runAfterDelay(2, () -> {
            growth.countHomes(village);
            var attempts = growth.decide(village);
            boolean builtWell = !attempts.isEmpty() && attempts.getFirst().building().equals(WELL)
                    && attempts.getFirst().outcome() == Outcome.STARTED;
            helper.assertTrue(builtWell, "a well should start, got " + attempts);
        });

        helper.succeedWhen(() -> {
            helper.assertTrue(village.construction().isEmpty(), "the well should finish");
            villages(helper).remove(village.id());
            builder.discard();
        });
    }

    /**
     * The third playtest: a village with its hall, a storehouse, a farm, spare beds, food and
     * materials felt no need and stopped for good. Now it builds what the town it wants to be asks
     * for: a second farm, as a work of prosperity.
     */
    static void aVillageWithStockAndNothingPressingBuildsForProsperity(GameTestHelper helper) {
        prepareGround(helper);
        var village = foundHamlet(helper, Landscape.PLAINS, "Prosperidade Teste");
        village.raiseLevel(VillageLevel.VILLAGE);
        village.growPopulation(4);
        for (int x = 2; x <= 10; x += 2) {
            placeBed(helper, new BlockPos(x, 1, 3)); // five beds: one spare, a quarter of the people
        }
        village.stockpile().deposit(ResourceId.parse("oak_log"), 200);
        village.stockpile().deposit(ResourceId.parse("cobblestone"), 200);
        village.stockpile().deposit(ResourceId.parse("coal"), 20);
        village.stockpile().deposit(ResourceId.parse("bread"), 80);
        village.plan().add(new Lot(TOWN_HALL, new Position(10_200, 1, 10_200), 1, 1));
        village.plan().add(new Lot(FARM, ELSEWHERE_1, 1, 1));
        village.plan().add(new Lot(STOREHOUSE, ELSEWHERE_2, 1, 1));
        // Its builder's workshop too, or the trades would press for one (and the town ask for it).
        village.plan().add(new Lot(BUILDERS_WORKSHOP, new Position(10_400, 1, 10_400), 1, 1));
        var growth = growth(helper);
        var builder = GameTestSupport.townsfolk(helper, CENTER.east());

        helper.runAfterDelay(2, () -> {
            growth.countHomes(village);
            var pressing = growth.why(village).stream().filter(reason -> reason.ranked().wanted())
                    .map(reason -> reason.ranked().need().id().path()).toList();
            helper.assertTrue(pressing.equals(java.util.List.of("prosperity")),
                    "only prosperity should press, got " + pressing + " with " + village.homes() + " beds");
            var attempts = growth.decide(village);
            boolean builtFarm = !attempts.isEmpty() && attempts.getFirst().building().equals(FARM)
                    && attempts.getFirst().outcome() == Outcome.STARTED;
            helper.assertTrue(builtFarm, "a second farm should start, got " + attempts);
        });

        helper.succeedWhen(() -> {
            helper.assertTrue(village.construction().isEmpty() && village.plan().lots().size() == 5,
                    "the farm should finish");
            villages(helper).remove(village.id());
            builder.discard();
        });
    }

    static void aSettledVillageBuildsNothing(GameTestHelper helper) {
        prepareGround(helper);
        var village = foundVillage(helper, Landscape.PLAINS, "Sossego Teste");
        village.stockpile().deposit(ResourceId.parse("oak_log"), 200);
        village.stockpile().deposit(ResourceId.parse("cobblestone"), 200);
        placeBed(helper, new BlockPos(4, 1, 4));
        placeBed(helper, new BlockPos(7, 1, 4));
        var center = helper.absolutePos(CENTER);

        helper.succeedWhen(() -> {
            // Bed POIs are registered a tick after the blocks; until then the village still lacks beds.
            helper.assertTrue(executeAt(helper, center, "citymustgrow debug needs") == 0, "no need once the beds count");
            helper.assertTrue(executeAt(helper, center, "citymustgrow debug grow") == 0, "nothing should start");
            helper.assertTrue(village.construction().isEmpty() && village.plan().lots().isEmpty(),
                    "a settled village reserves no lot");
            villages(helper).remove(village.id());
        });
    }

    /** Every template of the shipped building types loads, fits a lot, and has a priced bill. */
    static void shippedTemplatesAreBuildableAtAFairPrice(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var content = shippedContent(helper);
        var blueprints = new TemplateBlueprints(server);
        var problems = new ArrayList<String>();
        for (var type : content.buildings()) {
            for (var landscape : Landscape.values()) {
                for (var template : type.templatesFor(landscape)) {
                    blueprints.find(template).ifPresentOrElse(loaded -> {
                        var blueprint = loaded.blueprint();
                        boolean hall = type.id().equals(TOWN_HALL);
                        boolean improved = !content.progression().improvedFrom(type.id()).isEmpty();
                        int footprint = hall ? MAX_HALL_FOOTPRINT : improved ? MAX_IMPROVED_FOOTPRINT : MAX_FOOTPRINT;
                        int height = hall ? MAX_HALL_HEIGHT : improved ? MAX_IMPROVED_HEIGHT : MAX_HEIGHT;
                        if (Math.max(blueprint.width(), blueprint.depth()) > footprint || blueprint.height() > height) {
                            problems.add(template + " is too big");
                        }
                        blueprint.bill().keySet().stream()
                                .filter(item -> !content.materials().perItem().containsKey(item))
                                .forEach(item -> problems.add(template + " uses unpriced " + item));
                        var cost = content.materials().costOf(blueprint.bill());
                        long raw = cost.getOrDefault(LOGS, 0L) + cost.getOrDefault(COBBLESTONE, 0L);
                        if (type.id().equals(HOUSE) && (raw < CHEAPEST_HOUSE || raw > DEAREST_HOUSE)) {
                            problems.add(template + " costs " + cost);
                        }
                    }, () -> problems.add("no template " + template));
                }
            }
        }
        // What the generator draws for them, in every landscape's palette and every level's tier, at its two ends.
        for (var type : content.buildings()) {
            var asked = type.generated();
            if (asked.isEmpty()) {
                continue;
            }
            for (var landscape : Landscape.values()) {
                for (int level = VillageLevel.HAMLET; level <= VillageLevel.CAPITAL; level++) {
                    // The smallest and the largest it may be, each side within its own bounds (a storehouse is long).
                    for (var size : new int[][] {{asked.get().minWidth(), asked.get().minDepth()},
                            {asked.get().maxWidth(), asked.get().maxDepth()}}) {
                        var palette = Palettes.forVillage(landscape, level);
                        int version = Structures.generator(asked.get().type()).orElseThrow().version();
                        var recipe = java.util.stream.LongStream.range(0, 20)
                                .mapToObj(seed -> new StructureRecipe(asked.get().type(), version, size[0], size[1],
                                        asked.get().floors(), asked.get().beds(), palette, seed))
                                .filter(candidate -> Structures.emit(candidate).isPresent())
                                .findFirst();
                        if (recipe.isEmpty()) {
                            problems.add("no generated " + type.id() + " of " + size[0] + "x" + size[1] + " in " + palette);
                            continue;
                        }
                        blueprints.find(recipe.get().id()).ifPresentOrElse(loaded -> loaded.blueprint().bill().keySet().stream()
                                        .filter(item -> !content.materials().perItem().containsKey(item))
                                        .forEach(item -> problems.add("generated " + palette + " uses unpriced " + item)),
                                () -> problems.add("the game cannot read " + recipe.get().id()));
                    }
                }
            }
        }
        helper.assertTrue(problems.isEmpty(), problems.stream().distinct().limit(40).toList().toString());
        helper.succeed();
    }

    /**
     * Third playtest: a village that could pay but had no room said it lacked materials, then said
     * nothing, and searched its whole land again every three seconds. It now knows there is no
     * room, and looks again only when its lots change (or a while later).
     */
    static void aVillageWithNoRoomLooksAgainOnlyWhenItsLotsChange(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(23, ROOF, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        // A floor of planks all over: nothing natural to build on.
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(23, 0, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.OAK_PLANKS));
        var village = foundVillage(helper, Landscape.DESERT, "Sem Lugar Teste");
        village.plan().add(new Lot(TOWN_HALL, ELSEWHERE_2, 1, 1)); // a town has its hall: nothing holds the houses back
        village.growPopulation(CROWD);
        village.stockpile().deposit(ResourceId.parse("cobblestone"), DESERT_HOUSE);
        village.stockpile().deposit(ResourceId.parse("oak_log"), 10);
        village.stockpile().deposit(ResourceId.parse("coal"), 4);
        var growth = growth(helper);
        growth.countHomes(village);

        var crowded = growth.decide(village);
        // The planks are gone, there is room now; but the village looked a moment ago.
        prepareGround(helper);
        var again = growth.decide(village);
        // Its lots change (a mark for the wall, far away): it looks again.
        village.plan().add(new Lot(com.devscafe.citymustgrow.core.village.WallExpansions.MARK, ELSEWHERE_1, 1, 1));
        var changed = growth.decide(village);

        villages(helper).remove(village.id());
        helper.assertTrue(outcomeOf(crowded, HOUSE) == Outcome.NO_ROOM, "no house fits on planks, got " + crowded);
        helper.assertTrue(outcomeOf(again, HOUSE) == Outcome.NO_ROOM, "it does not search again at once, got " + again);
        helper.assertTrue(outcomeOf(changed, HOUSE) == Outcome.STARTED, "with its lots changed it looks and builds, got " + changed);
        helper.succeed();
    }

    /**
     * Village progression, step 1: a hamlet wants nothing but its town hall; the hall standing makes
     * it a village, and houses and farms open to it; people, a storehouse, two farms, a builder's
     * workshop and food make
     * it a town, and the market, the well and the watchtower open. At each level it can say what it
     * lacks for the next, and {@code debug grow why} runs on it.
     */
    static void aHamletRisesToAVillageAndThenToATown(GameTestHelper helper) {
        prepareGround(helper);
        var village = foundHamlet(helper, Landscape.PLAINS, "Subida Teste");
        village.growPopulation(CROWD);
        village.stockpile().deposit(ResourceId.parse("bread"), 400);
        var growth = growth(helper);
        var problems = new ArrayList<String>();

        var asHamlet = growth.needs(village).stream().map(BuildingType::id).toList();
        if (!asHamlet.equals(java.util.List.of(TOWN_HALL))) {
            problems.add("a hamlet wants only its town hall, got " + asHamlet);
        }
        var hall = new Lot(TOWN_HALL, ELSEWHERE_1, 1, 1);
        village.plan().add(hall);
        village.startConstruction(new Construction(hall, ResourceId.parse("hall"), 0));
        if (growth.advance(village).isPresent()) {
            problems.add("a hall still going up makes no village");
        }
        village.finishConstruction();
        var asVillage = growth.advance(village);
        if (asVillage.isEmpty() || asVillage.getAsInt() != VillageLevel.VILLAGE) {
            problems.add("with its hall standing the hamlet is a village, got " + asVillage);
        }
        var villageNeeds = growth.needs(village).stream().map(BuildingType::id).toList();
        if (!villageNeeds.contains(HOUSE) || !villageNeeds.contains(FARM) || villageNeeds.contains(WELL)) {
            problems.add("a village wants houses and farms, not yet a well, got " + villageNeeds);
        }
        var lacking = growth.progress(village).lacking().stream().map(lack -> lack.requirement().text()).toList();
        if (!lacking.equals(java.util.List.of("built.citymustgrow:storehouse >= 1", "built.citymustgrow:farm >= 2",
                "built.citymustgrow:builders_workshop >= 1"))) {
            problems.add("a fed, peopled village lacks a storehouse, two farms and a builder's workshop for a town, got "
                    + lacking);
        }
        var readings = growth.progress(village).lacking().stream().map(LevelGrowth.Lacking::readings).toList();
        if (!readings.equals(java.util.List.of(java.util.Map.of("built.citymustgrow:storehouse", 0.0),
                java.util.Map.of("built.citymustgrow:farm", 0.0), java.util.Map.of("built.citymustgrow:builders_workshop", 0.0)))) {
            problems.add("and says what it has of each, got " + readings);
        }

        village.plan().add(new Lot(STOREHOUSE, ELSEWHERE_2, 1, 1));
        var farm = new Lot(FARM, new Position(10_200, 1, 10_200), 1, 1);
        village.plan().add(farm);
        village.plan().add(new Lot(FARM, new Position(10_300, 1, 10_300), 1, 1));
        village.plan().add(new Lot(BUILDERS_WORKSHOP, new Position(10_400, 1, 10_400), 1, 1));
        // Deciding is enough to rise: the village looks at itself before it chooses what to build.
        growth.decide(village);
        if (village.level() != VillageLevel.TOWN) {
            problems.add("a storehouse, two farms, food and people make a town, got level " + village.level());
        }
        var townNeeds = growth.needs(village).stream().map(BuildingType::id).toList();
        if (!townNeeds.contains(WELL)) {
            problems.add("a town wants a well, got " + townNeeds);
        }
        boolean chronicled = village.life().chronicle().entries().stream()
                .filter(entry -> entry.key().equals(com.devscafe.citymustgrow.core.app.VillageProgress.LEVEL_UP))
                .map(com.devscafe.citymustgrow.core.village.Chronicle.Entry::amount).toList()
                .equals(java.util.List.of((long) VillageLevel.VILLAGE, (long) VillageLevel.TOWN));
        if (!chronicled) {
            problems.add("both rises are in its chronicle, got " + village.life().chronicle().entries());
        }
        var progress = growth.progress(village);
        if (progress.level() != VillageLevel.TOWN || progress.top() != VillageLevel.CAPITAL || progress.lacking().isEmpty()) {
            problems.add("a town knows what it lacks to be a walled town, got " + progress);
        }
        // Where villages decline, a town says what its own level asks and it shows no more; where they only grow, nothing.
        var declining = growth(helper).declining(() -> com.devscafe.citymustgrow.core.village.Decline.DEFAULT);
        if (!declining.progress(village).holding().shortOf().isEmpty()) {
            problems.add("a town with all a town is asked is short of nothing for its own level, got " + declining.progress(village).holding());
        }
        village.plan().remove(farm);
        var shortOf = declining.progress(village).holding().shortOf().stream()
                .map(lack -> lack.requirement().text() + " " + lack.readings()).toList();
        var onlyGrowing = growth.progress(village).holding().shortOf();
        village.plan().add(farm);
        if (!shortOf.equals(java.util.List.of("built.citymustgrow:farm >= 2 {built.citymustgrow:farm=1.0}")) || !onlyGrowing.isEmpty()) {
            problems.add("a town that lost a farm says what its own level asks and it has no more, and nothing where villages"
                    + " do not decline, got " + shortOf + " and " + onlyGrowing);
        }
        int explained = executeAt(helper, helper.absolutePos(CENTER), "citymustgrow debug grow why");

        village.construction().ifPresent(started -> village.finishConstruction());
        villages(helper).remove(village.id());
        helper.assertTrue(problems.isEmpty(), problems.toString());
        helper.assertTrue(explained >= 1, "debug grow why should explain a town that wants a well, got " + explained);
        helper.succeed();
    }

    private static Outcome outcomeOf(java.util.List<com.devscafe.citymustgrow.core.app.VillageGrowth.Attempt> attempts,
                                     ResourceId building) {
        return attempts.stream().filter(attempt -> attempt.building().equals(building))
                .map(com.devscafe.citymustgrow.core.app.VillageGrowth.Attempt::outcome).findFirst().orElse(null);
    }

    private static LevelGrowth growth(GameTestHelper helper) {
        var level = helper.getLevel();
        var content = shippedContent(helper);
        return new LevelGrowth(level, villages(helper), new TemplateBlueprints(level.getServer()), () -> content,
                new LotPlanner(SETTINGS));
    }

    private static WorldContent shippedContent(GameTestHelper helper) {
        return ContentLoader.load(helper.getLevel().getServer().getResourceManager(), 2, problem -> {
            throw helper.assertionException(Component.literal("shipped content problem: " + problem));
        });
    }

    private static void prepareGround(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(23, ROOF, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(23, 0, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
    }

    /** Both halves at absolute positions: relative ones are mirrored, which would split the bed. */
    private static void placeBed(GameTestHelper helper, BlockPos relativeFoot) {
        var foot = helper.absolutePos(relativeFoot);
        var bed = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH);
        helper.getLevel().setBlockAndUpdate(foot, bed.setValue(BedBlock.PART, BedPart.FOOT));
        helper.getLevel().setBlockAndUpdate(foot.north(), bed.setValue(BedBlock.PART, BedPart.HEAD));
    }

    /** A town: every building these tests are about is open to it. */
    private static Village foundVillage(GameTestHelper helper, Landscape landscape, String name) {
        var village = foundHamlet(helper, landscape, name);
        village.raiseLevel(VillageLevel.TOWN);
        return village;
    }

    /** A village as the world gives it: level 1, with everything still to earn. */
    private static Village foundHamlet(GameTestHelper helper, Landscape landscape, String name) {
        var level = helper.getLevel();
        var center = SettlementScanner.position(helper.absolutePos(CENTER));
        var village = Village.found(new VillageId(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8))),
                VillageSite.at(center, landscape), name, level.getSeed(), level.getGameTime());
        villages(helper).save(village);
        GameTestSupport.garrisoned(helper, village);
        return village;
    }
}
