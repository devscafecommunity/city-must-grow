package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.building.BuildingInspection;
import com.devscafe.citymustgrow.common.building.LevelConstruction;
import com.devscafe.citymustgrow.common.building.LevelFootpaths;
import com.devscafe.citymustgrow.common.building.LevelItemGroups;
import com.devscafe.citymustgrow.common.building.LevelRepairs;
import com.devscafe.citymustgrow.common.building.TemplateBlueprints;
import com.devscafe.citymustgrow.common.content.ContentLoader;
import com.devscafe.citymustgrow.common.planning.LevelTerrain;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.app.ConstructionService;
import com.devscafe.citymustgrow.core.building.Blueprint;
import com.devscafe.citymustgrow.core.building.BuilderTask;
import com.devscafe.citymustgrow.core.building.ConstructionWorld;
import com.devscafe.citymustgrow.core.building.Look;
import com.devscafe.citymustgrow.core.building.Orientation;
import com.devscafe.citymustgrow.core.building.Placement;
import com.devscafe.citymustgrow.core.planning.LotPlanner;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.devscafe.citymustgrow.core.work.WorkerBody;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Building as a craft (lot 8): foundations and water (R2.3, R2.8), the order and the look-over of a
 * finished house (R2.7, R2.8), a village's own style, colour and banner (R2.13) and its stones
 * wearing with the days (R2.14).
 */
final class ConstructionCraftGameTests {

    private static final ResourceId HOUSE = ResourceId.parse("village/plains/houses/plains_small_house_1");
    private static final BlockPos CENTER = new BlockPos(12, 1, 12);
    private static final int ROOF = 12;
    private static final LotPlanner.Settings SETTINGS = new LotPlanner.Settings(8, 3, 1, 2, 1);

    private ConstructionCraftGameTests() {
    }

    /**
     * A foundation step lays cobblestone, a fill step dirt; a block that can hold water holds it in a
     * water source and not in the air, whatever the template says; doors and beds are details.
     */
    static void foundationsHoldAndWaterStaysWhereItWas(GameTestHelper helper) {
        var level = helper.getLevel();
        var blueprints = new TemplateBlueprints(level.getServer());
        var house = blueprints.find(HOUSE).orElseThrow();
        var world = new LevelConstruction(level, blueprints);

        var stone = helper.absolutePos(new BlockPos(1, 1, 1));
        expect(helper, world.place(position(stone), house.blueprint(), new Placement(0, -1, 0, Placement.NO_STATE,
                Placement.Kind.FOUNDATION), 0), ConstructionWorld.Result.PLACED);
        helper.assertTrue(level.getBlockState(stone).is(Blocks.COBBLESTONE), "the foundation should be cobblestone");

        var stairs = house.blueprint().placements().stream()
                .filter(placement -> house.palette().get(placement.state()).is(Blocks.OAK_STAIRS))
                .findFirst().orElseThrow();
        var wet = helper.absolutePos(new BlockPos(3, 1, 1));
        level.setBlock(wet, Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS);
        expect(helper, world.place(position(wet), house.blueprint(), stairs, 0), ConstructionWorld.Result.PLACED);
        helper.assertTrue(level.getBlockState(wet).is(Blocks.OAK_STAIRS)
                && level.getBlockState(wet).getValue(BlockStateProperties.WATERLOGGED), "stairs in water hold the water");
        var dry = helper.absolutePos(new BlockPos(5, 1, 1));
        expect(helper, world.place(position(dry), house.blueprint(), stairs, 0), ConstructionWorld.Result.PLACED);
        helper.assertTrue(!level.getBlockState(dry).getValue(BlockStateProperties.WATERLOGGED), "stairs in the air are dry");
        helper.assertTrue(world.effort(house.blueprint(), stairs) == 1, "wooden stairs take one turn");

        var kinds = house.blueprint().placements().stream()
                .filter(placement -> placement.kind().builds())
                .filter(placement -> {
                    var block = house.palette().get(placement.state()).getBlock();
                    return block instanceof DoorBlock || block instanceof BedBlock;
                })
                .map(Placement::kind).distinct().toList();
        helper.assertTrue(kinds.equals(java.util.List.of(Placement.Kind.DETAIL)), "doors and beds are details, got " + kinds);
        helper.assertTrue(house.palette().get(stairs.state()).getBlock() instanceof StairBlock && stairs.kind() == Placement.Kind.SOLID,
                "stairs are the body");
        helper.succeed();
    }

    /**
     * A finished house is looked over: whole, it has nothing missing; a door half or a roof block gone
     * is found and left to the repairs. Once its footpath is laid its door opens onto a way, and the
     * village's banner hangs by it.
     */
    static void aFinishedHouseIsLookedOver(GameTestHelper helper) {
        clear(helper);
        var level = helper.getLevel();
        var blueprints = new TemplateBlueprints(level.getServer());
        var house = blueprints.find(HOUSE).orElseThrow();
        var village = village(helper, Landscape.PLAINS);
        var service = start(helper, village, house.blueprint());
        var site = village.construction().orElseThrow();
        buildAtOnce(village, house.blueprint(), new LevelConstruction(level, blueprints));
        var center = village.site().center();

        var whole = BuildingInspection.inspect(level, house, site.lot(), site.rotation(), center);
        helper.assertTrue(!whole.missingBlocks() && whole.door().isPresent(), "a whole house misses nothing: " + whole);
        new LevelFootpaths(level).connect(village, site.lot(),
                Optional.of(house.blueprint().front().rotated(site.rotation())));
        var connected = BuildingInspection.inspect(level, house, site.lot(), site.rotation(), center);
        helper.assertTrue(connected.sound(), "with its footpath the house is sound: " + connected.problems());

        var door = connected.door().orElseThrow();
        helper.assertTrue(BuildingInspection.hangBanner(level, door, site.lot(), "lime"),
                "the banner should hang beside the door at " + door.toShortString() + ": "
                        + BlockPos.betweenClosedStream(door.offset(-1, 0, -1), door.offset(1, 1, 1))
                                .map(pos -> pos.subtract(door).toShortString() + "=" + level.getBlockState(pos).getBlock())
                                .toList());
        helper.assertTrue(BlockPos.betweenClosedStream(door.offset(-2, 0, -2), door.offset(2, 2, 2))
                .anyMatch(pos -> level.getBlockState(pos).is(Blocks.LIME_WALL_BANNER)), "a lime banner hangs by the door");

        level.setBlock(door.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        int top = house.blueprint().placements().stream().filter(placement -> placement.kind().builds())
                .filter(placement -> house.blueprint().items().containsKey(placement.state()))
                .mapToInt(Placement::y).max().orElseThrow();
        var roofBlock = house.blueprint().placements().stream()
                .filter(placement -> placement.y() == top && placement.kind().builds())
                .filter(placement -> house.blueprint().items().containsKey(placement.state()))
                .findFirst().orElseThrow();
        var roofAt = Orientation.place(site.lot(), house.blueprint(), site.rotation(), roofBlock);
        level.setBlock(new BlockPos(roofAt.x(), roofAt.y(), roofAt.z()), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);

        var broken = BuildingInspection.inspect(level, house, site.lot(), site.rotation(), center);
        helper.assertTrue(broken.problems().contains(BuildingInspection.Problem.DOOR)
                && broken.problems().contains(BuildingInspection.Problem.ROOF) && broken.missingBlocks(),
                "a missing door half and roof block should be found: " + broken.problems());
        var repairs = new LevelRepairs(level, villages(helper), blueprints, () -> service, id -> false);
        repairs.works().finished(village.id(), site.lot(), house.blueprint().id(), site.rotation());
        helper.assertTrue(repairs.inspect(village).size() == 1, "the repairs see the same damage");
        villages(helper).remove(village.id());
        helper.succeed();
    }

    /**
     * A jungle village builds the plains house in jungle wood with some mossy stone, its beds in its
     * own colour; its bill follows the swap. As the days go by, a few of its stones wear.
     */
    static void aJungleVillageBuildsInItsOwnStyleAndItAges(GameTestHelper helper) {
        clear(helper);
        var level = helper.getLevel();
        var blueprints = new TemplateBlueprints(level.getServer());
        var village = village(helper, Landscape.JUNGLE);
        var style = blueprints.styles().of(village);
        helper.assertTrue(style.isPresent() && style.get().weathering(), "the jungle style should be shipped and weather");
        var dressedId = blueprints.styles().dress(HOUSE, village);
        var dressed = blueprints.find(dressedId).orElseThrow();
        var plain = blueprints.find(HOUSE).orElseThrow();
        var colour = Look.colourOf(village);

        helper.assertTrue(dressed.palette().stream().noneMatch(state -> state.is(Blocks.OAK_PLANKS))
                && dressed.palette().stream().anyMatch(state -> state.is(Blocks.JUNGLE_PLANKS)),
                "oak planks should become jungle planks: " + dressed.palette());
        helper.assertTrue(dressed.blueprint().bill().containsKey(ResourceId.parse("jungle_planks"))
                && !dressed.blueprint().bill().containsKey(ResourceId.parse("oak_planks")), "the bill follows the style");
        helper.assertTrue(dressed.blueprint().placements().size() == plain.blueprint().placements().size(),
                "the shape stays the same");
        dressed.palette().stream().filter(state -> state.getBlock() instanceof BedBlock).forEach(bed ->
                helper.assertTrue(BuiltInRegistries.BLOCK.getKey(bed.getBlock()).getPath().equals(colour + "_bed"),
                        "beds should be " + colour + ", got " + bed));

        var service = start(helper, village, dressed.blueprint());
        var site = village.construction().orElseThrow();
        buildAtOnce(village, dressed.blueprint(), new LevelConstruction(level, blueprints));
        service.finish(village);
        var repairs = new LevelRepairs(level, villages(helper), blueprints, () -> service, id -> false);
        repairs.works().finished(village.id(), site.lot(), dressedId, site.rotation());
        int worn = 0;
        for (long day = 0; day < 60 && worn == 0; day++) {
            worn += repairs.weather(village, day);
        }
        helper.assertTrue(worn > 0, "some stone should wear in sixty days");
        helper.assertTrue(repairs.inspect(village).isEmpty(), "worn stone still counts as built");
        villages(helper).remove(village.id());
        helper.succeed();
    }

    private static ConstructionService start(GameTestHelper helper, Village village, Blueprint blueprint) {
        var level = helper.getLevel();
        var materials = ContentLoader.load(level.getServer().getResourceManager(), 2, problem -> { }).materials();
        village.stockpile().deposit(ResourceId.parse("oak_log"), 80);
        village.stockpile().deposit(ResourceId.parse("cobblestone"), 80);
        village.stockpile().deposit(ResourceId.parse("coal"), 8);
        var service = new ConstructionService(villages(helper), new LotPlanner(SETTINGS), materials, new LevelItemGroups());
        var outcome = service.start(village, blueprint, new LevelTerrain(level));
        helper.assertTrue(outcome == ConstructionService.Outcome.STARTED, "the house should start, got " + outcome);
        return service;
    }

    private static void clear(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(23, ROOF, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(23, 0, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
    }

    private static Village village(GameTestHelper helper, Landscape landscape) {
        var level = helper.getLevel();
        var center = SettlementScanner.position(helper.absolutePos(CENTER));
        var village = Village.found(new VillageId(UUID.randomUUID()), VillageSite.at(center, landscape),
                "Ofício Teste", level.getSeed(), level.getGameTime());
        villages(helper).save(village);
        return village;
    }

    private static void buildAtOnce(Village village, Blueprint blueprint, LevelConstruction world) {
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
        var task = new BuilderTask(construction, blueprint, world, body, () -> { }, () -> { });
        for (int i = 0; i < 50_000 && !task.finished(); i++) {
            task.step();
        }
    }

    private static void expect(GameTestHelper helper, ConstructionWorld.Result actual, ConstructionWorld.Result expected) {
        helper.assertTrue(actual == expected, "expected " + expected + ", got " + actual);
    }

    private static Position position(BlockPos pos) {
        return new Position(pos.getX(), pos.getY(), pos.getZ());
    }
}
