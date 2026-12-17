package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.ActorType;
import com.devscafe.citymustgrow.common.building.LevelItemGroups;
import com.devscafe.citymustgrow.common.building.TemplateBlueprints;
import com.devscafe.citymustgrow.common.building.TownHall;
import com.devscafe.citymustgrow.common.content.ContentLoader;
import com.devscafe.citymustgrow.common.building.WorksSavedData;
import com.devscafe.citymustgrow.common.storehouse.VillageChestBlocks;
import com.devscafe.citymustgrow.core.app.GeneratedPlaces;
import com.devscafe.citymustgrow.core.building.Orientation;
import com.devscafe.citymustgrow.core.building.Placement;
import com.devscafe.citymustgrow.core.structure.HallGenerator;
import com.devscafe.citymustgrow.core.structure.Palettes;
import com.devscafe.citymustgrow.core.structure.StructureRecipe;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.common.planning.LevelTerrain;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.app.ConstructionService;
import com.devscafe.citymustgrow.core.planning.LotPlanner;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Plots;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** A found village gets going on its own: its town hall's land, its own builder, its bell in the hall. */
final class FoundingGameTests {

    private static final BlockPos CENTER = new BlockPos(24, 1, 24);
    /** The height of {@code citymustgrow:defense_area}: its barrier ceiling. */
    private static final int ROOF = 8;
    private static final ResourceId HOUSE = ResourceId.parse("minecraft:village/plains/houses/plains_small_house_1");

    private FoundingGameTests() {
    }

    /**
     * Within a few seconds a found village sets land aside for its town hall, as close to its bell
     * as the ground allows: wide enough for the castle it will grow into, off the plaza, not counted
     * as a town hall yet.
     */
    static void aFoundVillageSetsItsTownHallPlotAside(GameTestHelper helper) {
        floor(helper, 47);
        var village = found(helper, "Praça Teste", CENTER);

        helper.succeedWhen(() -> {
            var plot = Plots.plotFor(village.plan(), TownHall.ID);
            helper.assertTrue(plot.isPresent(), "the village should set a plot aside for its town hall");
            var lot = plot.orElseThrow();
            // The plot is as wide as the castle the hall will grow into (27): on a floor of 48 kept 5 off
            // the bell it cannot lie on it, so it is set on the level land beyond, as near as it lies.
            helper.assertTrue(lot.width() == 27 && lot.depth() == 27, "the plot should keep the castle's ground: " + lot);
            helper.assertTrue(lot.distanceSquaredTo(village.site().center()) >= 25, "the plot should keep off the plaza");
            helper.assertTrue(TownHall.built(village).isEmpty(), "a plot is not a town hall");
            clear(helper, village, 47);
        });
    }

    /** The town hall is finished: the bell moves into it, the old one comes down, the village centers there. */
    static void theBellMovesIntoTheFinishedTownHall(GameTestHelper helper) {
        floor(helper, 47);
        helper.setBlock(CENTER, Blocks.BELL);
        var village = found(helper, "Sino Novo Teste", CENTER);
        var hallOrigin = helper.absolutePos(new BlockPos(32, 0, 32));
        var hall = new Lot(TownHall.ID, SettlementScanner.position(hallOrigin), 7, 7);
        village.plan().add(hall);

        var bell = TownHall.moveBellInto(helper.getLevel(), village, hall);

        helper.assertTrue(bell.isPresent(), "the hall should have room for the bell");
        helper.assertTrue(helper.getLevel().getBlockState(bell.orElseThrow()).is(Blocks.BELL), "the bell should hang in the hall");
        helper.assertTrue(helper.getBlockState(CENTER).isAir(), "the old bell should be taken down");
        helper.assertTrue(village.site().center().equals(SettlementScanner.position(bell.orElseThrow())),
                "the village should center on its bell in the hall");
        helper.assertTrue(hall.distanceSquaredTo(village.site().center()) == 0, "the new center lies in the hall");
        // RP.7: the hall gets the workstations of the librarian, the cartographer and the cleric, and the
        // strategist's table and the village board, once.
        int placed = TownHall.furnish(helper.getLevel(), village, hall);
        int again = TownHall.furnish(helper.getLevel(), village, hall);
        var inHall = BlockPos.betweenClosedStream(helper.absolutePos(new BlockPos(32, 0, 32)),
                helper.absolutePos(new BlockPos(38, 4, 38))).map(pos -> helper.getLevel().getBlockState(pos)).toList();
        helper.assertTrue(placed == 5 && again == 0, "five stations once, got " + placed + " then " + again);
        helper.assertTrue(inHall.stream().anyMatch(state -> state.is(Blocks.LECTERN))
                && inHall.stream().anyMatch(state -> state.is(Blocks.CARTOGRAPHY_TABLE))
                && inHall.stream().anyMatch(state -> state.is(Blocks.BREWING_STAND))
                && inHall.stream().anyMatch(state -> state.is(com.devscafe.citymustgrow.common.defense.StrategistTableBlocks.block()))
                && inHall.stream().anyMatch(state -> state.is(com.devscafe.citymustgrow.common.info.VillageBoardBlocks.block())),
                "lectern, table, stand, strategist's table and board in the hall");
        clear(helper, village, 47);
        helper.succeed();
    }

    /**
     * A village with no unemployed villager at all (a natural one, where everyone has a trade)
     * still builds: its own builder comes and the works get going.
     */
    static void aVillageWithoutIdleVillagersGetsItsOwnBuilder(GameTestHelper helper) {
        floor(helper, 47);
        var village = found(helper, "Construtor Teste", CENTER);
        var server = helper.getLevel().getServer();
        var house = new TemplateBlueprints(server).find(HOUSE)
                .orElseThrow(() -> helper.assertionException(Component.literal("no " + HOUSE)));
        var materials = ContentLoader.load(server.getResourceManager(), 2, problem -> { }).materials();
        village.stockpile().deposit(ResourceId.parse("oak_log"), 60);
        village.stockpile().deposit(ResourceId.parse("cobblestone"), 60);
        village.stockpile().deposit(ResourceId.parse("coal"), 4);
        var outcome = new ConstructionService(villages(helper), new LotPlanner(LotPlanner.Settings.defaults()), materials,
                new LevelItemGroups()).start(village, house.blueprint(), new LevelTerrain(helper.getLevel()));
        helper.assertTrue(outcome == ConstructionService.Outcome.STARTED, "construction should start, got " + outcome);

        helper.succeedWhen(() -> {
            var builders = helper.getEntities(ActorType.get(), CENTER, 40).stream()
                    .filter(actor -> actor.persona().filter(ResourceId.parse("citymustgrow:builder")::equals).isPresent())
                    .toList();
            helper.assertTrue(builders.size() == 1, "one builder of the village should come, got " + builders.size());
            helper.assertTrue(village.construction().map(site -> site.stepsDone() >= 20).orElse(true),
                    "the works should get going, at " + village.construction().map(site -> site.stepsDone()).orElse(-1));
            builders.forEach(Entity::discard);
            clear(helper, village, 47);
        });
    }

    /**
     * Decision §3: the builder works with tools, so it is an actor, and one of the people. A village
     * with villagers to spare sends for no one: one of them takes up the builder's office, still
     * counted, wearing its name, and another stays a villager.
     */
    static void aVillageWithPeopleToSpareMakesOneOfThemItsBuilder(GameTestHelper helper) {
        floor(helper, 47);
        var village = found(helper, "Oficio Construtor Teste", CENTER);
        var server = helper.getLevel().getServer();
        var level = helper.getLevel();
        var villagers = List.of(helper.spawn(net.minecraft.world.entity.EntityType.VILLAGER, CENTER.east(2)),
                helper.spawn(net.minecraft.world.entity.EntityType.VILLAGER, CENTER.south(2)));
        var people = village.census().livingPeople();
        for (int i = 0; i < villagers.size(); i++) {
            villagers.get(i).setNoAi(true);
            village.census().bind(people.get(i).id(), villagers.get(i).getUUID());
        }
        var house = new TemplateBlueprints(server).find(HOUSE)
                .orElseThrow(() -> helper.assertionException(Component.literal("no " + HOUSE)));
        var materials = ContentLoader.load(server.getResourceManager(), 2, problem -> { }).materials();
        village.stockpile().deposit(ResourceId.parse("oak_log"), 60);
        village.stockpile().deposit(ResourceId.parse("cobblestone"), 60);
        village.stockpile().deposit(ResourceId.parse("coal"), 4);
        var outcome = new ConstructionService(villages(helper), new LotPlanner(LotPlanner.Settings.defaults()), materials,
                new LevelItemGroups()).start(village, house.blueprint(), new LevelTerrain(helper.getLevel()));
        helper.assertTrue(outcome == ConstructionService.Outcome.STARTED, "construction should start, got " + outcome);

        helper.succeedWhen(() -> {
            var builders = helper.getEntities(ActorType.get(), CENTER, 40).stream()
                    .filter(actor -> actor.persona().filter(ResourceId.parse("citymustgrow:builder")::equals).isPresent())
                    .toList();
            helper.assertTrue(builders.size() == 1, "one builder of the village, got " + builders.size());
            var person = village.census().byBody(builders.getFirst().getUUID());
            helper.assertTrue(person.isPresent() && person.get().serving() && !person.get().soldier() && !person.get().inDefense(),
                    "the builder is one of the people, in a civil office: " + person);
            helper.assertTrue(builders.getFirst().getCustomName() != null
                            && builders.getFirst().getCustomName().getString().contains(person.get().fullName()),
                    "it wears its name, got " + builders.getFirst().getCustomName());
            helper.assertTrue(villagers.stream().filter(Entity::isAlive).count() == 1, "the other stays a villager");
            helper.assertTrue(village.population() == 2, "two people still, got " + village.population());
            helper.assertTrue(village.construction().map(site -> site.stepsDone() >= 20).orElse(true),
                    "the works should get going, at " + village.construction().map(site -> site.stepsDone()).orElse(-1));
            builders.forEach(Entity::discard);
            villagers.forEach(Entity::discard);
            clear(helper, village, 47);
        });
    }

    /**
     * Decision oficinas-vivas §3: every builder's table of a builder's workshop that stands is one
     * more work at a time, each with its builder; the inhabitant a player named at a table is one of
     * them. Two houses go up side by side, each getting on.
     */
    static void aBuildersTableAddsAWorkAndTheBuilderNamedAtItBuildsIt(GameTestHelper helper) {
        floor(helper, 47);
        var village = found(helper, "Mesa Teste", CENTER);
        var server = helper.getLevel().getServer();
        var level = helper.getLevel();
        var villagers = List.of(helper.spawn(net.minecraft.world.entity.EntityType.VILLAGER, CENTER.east(2)),
                helper.spawn(net.minecraft.world.entity.EntityType.VILLAGER, CENTER.south(2)),
                helper.spawn(net.minecraft.world.entity.EntityType.VILLAGER, CENTER.west(2)),
                helper.spawn(net.minecraft.world.entity.EntityType.VILLAGER, CENTER.north(2)));
        while (village.census().livingPeople().size() < villagers.size()) {
            village.census().arrive(village.day() - 10);
        }
        var people = village.census().livingPeople();
        for (int i = 0; i < villagers.size(); i++) {
            villagers.get(i).setNoAi(true);
            village.census().bind(people.get(i).id(), villagers.get(i).getUUID());
        }
        // A builder's workshop stands (far off: only its table counts), and a player named the last of them at it.
        village.plan().add(new com.devscafe.citymustgrow.core.village.Lot(ResourceId.parse("citymustgrow:builders_workshop"),
                new com.devscafe.citymustgrow.core.village.Position(village.site().center().x() + 400, village.site().center().y(),
                        village.site().center().z() + 400), 10, 13));
        var named = people.get(villagers.size() - 1).id();
        var table = helper.absolutePos(CENTER).offset(400, 0, 400);
        var tables = level.getDataStorage().computeIfAbsent(com.devscafe.citymustgrow.common.building.BuildersTablesSavedData.TYPE);
        tables.name(table, village.id(), java.util.Optional.of(named));
        helper.assertTrue(com.devscafe.citymustgrow.core.app.BuilderSlots.capacity(village) == 2, "two works at a time");

        var house = new TemplateBlueprints(server).find(HOUSE)
                .orElseThrow(() -> helper.assertionException(Component.literal("no " + HOUSE)));
        var materials = ContentLoader.load(server.getResourceManager(), 2, problem -> { }).materials();
        village.stockpile().deposit(ResourceId.parse("oak_log"), 120);
        village.stockpile().deposit(ResourceId.parse("cobblestone"), 120);
        village.stockpile().deposit(ResourceId.parse("coal"), 8);
        var service = new ConstructionService(villages(helper), new LotPlanner(LotPlanner.Settings.defaults()), materials,
                new LevelItemGroups());
        for (int i = 0; i < 2; i++) {
            var outcome = service.start(village, house.blueprint(), new LevelTerrain(level));
            helper.assertTrue(outcome == ConstructionService.Outcome.STARTED, "house " + i + " should start, got " + outcome);
        }
        helper.assertTrue(service.start(village, house.blueprint(), new LevelTerrain(level)) == ConstructionService.Outcome.BUSY,
                "a third waits: one table, two works");
        var works = village.constructions();

        helper.succeedWhen(() -> {
            var builders = helper.getEntities(ActorType.get(), CENTER, 40).stream()
                    .filter(actor -> actor.persona().filter(ResourceId.parse("citymustgrow:builder")::equals).isPresent())
                    .toList();
            helper.assertTrue(builders.size() == 2, "a builder for each work, got " + builders.size());
            helper.assertTrue(builders.stream().anyMatch(actor -> village.census().byBody(actor.getUUID())
                            .filter(person -> person.id().equals(named)).isPresent()),
                    "the one named at the table builds");
            for (var work : works) {
                helper.assertTrue(!village.constructions().contains(work) || work.stepsDone() >= 15,
                        "each work gets on, " + work.lot().origin() + " at " + work.stepsDone());
            }
            builders.forEach(Entity::discard);
            villagers.forEach(Entity::discard);
            tables.forget(village.id());
            clear(helper, village, 47);
        });
    }

    /**
     * A hall the generator drew stands on a lot with ground left out of doors (a path, posts,
     * bushes; a castle's courtyard, later): the bell, the workstations and the chest go inside it,
     * where the plan says its inside is (docs/decisions/integracao-dos-geradores.md, step 2).
     */
    static void theBellAndTheWorkstationsGoInsideAGeneratedHall(GameTestHelper helper) {
        floor(helper, 47);
        var level = helper.getLevel();
        var problems = new java.util.ArrayList<String>();
        int height = 0;
        // Two halls of the generator, facing two ways: each its village, its bell out on the plaza, its chest by it.
        for (var hall : List.of(new Object[] {"Salão Norte Teste", 14, 12, 0L, new BlockPos(2, 0, 2), new BlockPos(10, 1, 22)},
                new Object[] {"Salão Sul Teste", 13, 11, 4L, new BlockPos(26, 0, 30), new BlockPos(30, 1, 24)})) {
            var bellAt = (BlockPos) hall[5];
            helper.setBlock(bellAt, Blocks.BELL);
            helper.setBlock(bellAt.east(2), VillageChestBlocks.block());
            var village = found(helper, (String) hall[0], bellAt);
            village.establishStorehouse(SettlementScanner.position(helper.absolutePos(bellAt.east(2))));
            var recipe = new StructureRecipe(HallGenerator.TYPE, HallGenerator.VERSION, (int) hall[1], (int) hall[2], 1, 0,
                    Palettes.DEFAULT, (long) hall[3]);
            var lot = raise(helper, village, recipe, (BlockPos) hall[4]);
            height = Math.max(height, lot.height());
            var inside = GeneratedPlaces.indoors(lot.lot(), recipe.id(), 0);

            var bell = TownHall.moveBellInto(level, village, lot.lot());
            int placed = TownHall.furnish(level, village, lot.lot());
            var chest = village.storehouse().orElseThrow().chest();
            var stations = BlockPos.betweenClosedStream(new BlockPos(lot.lot().origin().x(), lot.lot().origin().y(), lot.lot().origin().z()),
                            new BlockPos(lot.lot().maxX(), lot.lot().origin().y() + lot.height(), lot.lot().maxZ()))
                    .filter(pos -> level.getBlockState(pos).is(Blocks.LECTERN) || level.getBlockState(pos).is(Blocks.CARTOGRAPHY_TABLE)
                            || level.getBlockState(pos).is(Blocks.BREWING_STAND)
                            || level.getBlockState(pos).is(com.devscafe.citymustgrow.common.defense.StrategistTableBlocks.block())
                            || level.getBlockState(pos).is(com.devscafe.citymustgrow.common.info.VillageBoardBlocks.block()))
                    .map(pos -> new Position(pos.getX(), pos.getY(), pos.getZ()))
                    .toList();
            villages(helper).remove(village.id());
            String name = (String) hall[0];
            if (bell.isEmpty() || !inside.contains(SettlementScanner.position(bell.get()))) {
                problems.add(name + ": the bell should hang inside, at " + bell);
            }
            if (placed != 5 || stations.size() != 5 || !inside.containsAll(stations)) {
                problems.add(name + ": five stations inside, got " + placed + " at " + stations);
            }
            if (!inside.contains(chest)) {
                problems.add(name + ": the chest should follow the bell inside, at " + chest);
            }
        }
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(47, height + 1, 47))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        helper.assertTrue(problems.isEmpty(), problems.toString());
        helper.succeed();
    }

    private record Raised(Lot lot, int height) {
    }

    /** The hall of {@code recipe} raised at once at {@code corner}, as its builder leaves it, and remembered as the village's work. */
    private static Raised raise(GameTestHelper helper, Village village, StructureRecipe recipe, BlockPos corner) {
        var level = helper.getLevel();
        var loaded = new TemplateBlueprints(level.getServer()).find(recipe.id()).orElseThrow(() -> helper.assertionException(
                Component.literal("no " + recipe.id())));
        var blueprint = loaded.blueprint();
        var at = helper.absolutePos(corner);
        var lot = new Lot(TownHall.ID, new Position(at.getX(), at.getY(), at.getZ()), blueprint.width(), blueprint.depth());
        for (var placement : blueprint.placements()) {
            var cell = Orientation.place(lot, blueprint, 0, placement);
            var pos = new BlockPos(cell.x(), cell.y(), cell.z());
            if (placement.kind() == Placement.Kind.AIR) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            } else if (placement.kind().builds()) {
                level.setBlock(pos, loaded.palette().get(placement.state()), Block.UPDATE_CLIENTS);
            }
        }
        village.plan().add(lot);
        level.getDataStorage().computeIfAbsent(WorksSavedData.TYPE).finished(village.id(), lot, recipe.id(), 0);
        return new Raised(lot, blueprint.height());
    }

    private static Village found(GameTestHelper helper, String name, BlockPos relative) {
        var level = helper.getLevel();
        var village = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(relative)), Landscape.PLAINS), name,
                level.getSeed(), level.getGameTime());
        village.growPopulation(2);
        villages(helper).save(village);
        GameTestSupport.garrisoned(helper, village);
        return village;
    }

    /**
     * Grass to build on, and no barrier ceiling over it: the test area is roofed just above its
     * height, and a roof is no ground to plan lots on.
     */
    private static void floor(GameTestHelper helper, int size) {
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(size, ROOF, size))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(size, 0, size))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
    }

    private static void clear(GameTestHelper helper, Village village, int size) {
        villages(helper).remove(village.id());
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(size, ROOF - 1, size))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
    }
}
