package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.ActorType;
import com.devscafe.citymustgrow.common.building.LevelItemGroups;
import com.devscafe.citymustgrow.common.building.TemplateBlueprints;
import com.devscafe.citymustgrow.common.building.TownHall;
import com.devscafe.citymustgrow.common.content.ContentLoader;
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
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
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
     * as the ground allows: on the floor, off the plaza, not counted as a town hall yet.
     */
    static void aFoundVillageSetsItsTownHallPlotAside(GameTestHelper helper) {
        floor(helper, 47);
        var village = found(helper, "Praça Teste", CENTER);

        helper.succeedWhen(() -> {
            var plot = Plots.plotFor(village.plan(), TownHall.ID);
            helper.assertTrue(plot.isPresent(), "the village should set a plot aside for its town hall");
            var lot = plot.orElseThrow();
            var min = helper.absolutePos(BlockPos.ZERO);
            helper.assertTrue(lot.origin().x() >= min.getX() && lot.maxX() <= min.getX() + 47
                            && lot.origin().z() >= min.getZ() && lot.maxZ() <= min.getZ() + 47,
                    "the plot should lie on the floor: " + lot);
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
        // RP.7: the hall gets the workstations of the librarian, the cartographer and the cleric, once.
        int placed = TownHall.furnish(helper.getLevel(), hall);
        int again = TownHall.furnish(helper.getLevel(), hall);
        var inHall = BlockPos.betweenClosedStream(helper.absolutePos(new BlockPos(32, 0, 32)),
                helper.absolutePos(new BlockPos(38, 4, 38))).map(pos -> helper.getLevel().getBlockState(pos)).toList();
        helper.assertTrue(placed == 3 && again == 0, "three workstations once, got " + placed + " then " + again);
        helper.assertTrue(inHall.stream().anyMatch(state -> state.is(Blocks.LECTERN))
                && inHall.stream().anyMatch(state -> state.is(Blocks.CARTOGRAPHY_TABLE))
                && inHall.stream().anyMatch(state -> state.is(Blocks.BREWING_STAND)), "lectern, table and stand in the hall");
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
