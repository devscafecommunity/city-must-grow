package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.building.LevelConstruction;
import com.devscafe.citymustgrow.common.building.LevelFootpaths;
import com.devscafe.citymustgrow.common.building.LevelItemGroups;
import com.devscafe.citymustgrow.common.building.TemplateBlueprints;
import com.devscafe.citymustgrow.common.content.ContentLoader;
import com.devscafe.citymustgrow.common.planning.LevelTerrain;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.app.ConstructionService;
import com.devscafe.citymustgrow.core.building.ConstructionWorld;
import com.devscafe.citymustgrow.core.building.Orientation;
import com.devscafe.citymustgrow.core.building.Placement;
import com.devscafe.citymustgrow.core.planning.LotPlanner;
import com.devscafe.citymustgrow.core.village.Construction;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * A village builds a vanilla plains house: it pays the materials from its stock, reserves a lot,
 * and a villager raises the house block by block until it matches the template exactly.
 */
final class BuildingGameTests {

    private static final ResourceId HOUSE = ResourceId.parse("village/plains/houses/plains_small_house_1");
    private static final BlockPos CENTER = new BlockPos(12, 1, 12);
    /** The barrier roof sits right above the 12-high build_area structure. */
    private static final int ROOF = 12;
    /** Small radius so the lot stays inside the 24x24 test area. */
    private static final LotPlanner.Settings SETTINGS = new LotPlanner.Settings(8, 3, 1, 2, 1);

    private BuildingGameTests() {
    }

    static void villagersBuildAVanillaHouse(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(23, ROOF, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(23, 0, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        var server = helper.getLevel().getServer();
        var blueprints = new TemplateBlueprints(server);
        var house = blueprints.find(HOUSE).orElseThrow(() -> helper.assertionException(Component.literal("no " + HOUSE)));
        var materials = ContentLoader.load(server.getResourceManager(), 2, problem -> { }).materials();
        var cost = materials.costOf(house.blueprint().bill());

        var village = foundVillage(helper);
        village.stockpile().deposit(ResourceId.parse("oak_log"), 60);
        village.stockpile().deposit(ResourceId.parse("cobblestone"), 60);
        village.stockpile().deposit(ResourceId.parse("coal"), 4);
        var service = new ConstructionService(villages(helper), new LotPlanner(SETTINGS), materials, new LevelItemGroups());
        var outcome = service.start(village, house.blueprint(), new LevelTerrain(helper.getLevel()));
        helper.assertTrue(outcome == ConstructionService.Outcome.STARTED, "construction should start, got " + outcome
                + " for cost " + cost);
        Construction site = village.construction().orElseThrow();
        var builder = helper.spawn(EntityType.VILLAGER, CENTER.east());
        var started = new AtomicReference<>(site);

        helper.succeedWhen(() -> {
            helper.assertTrue(village.construction().isEmpty(), "the house should be finished");
            var wrong = house.blueprint().placements().stream()
                    .filter(placement -> placement.kind() == Placement.Kind.SOLID)
                    .map(placement -> {
                        var at = Orientation.place(started.get().lot(), house.blueprint(), started.get().rotation(), placement);
                        var pos = new BlockPos(at.x(), at.y(), at.z());
                        var expected = LevelConstruction.turned(house.palette().get(placement.state()), started.get().rotation());
                        var actual = helper.getLevel().getBlockState(pos);
                        return sameBuild(actual, expected) ? null : pos.toShortString() + " " + expected + " but " + actual;
                    })
                    .filter(Objects::nonNull)
                    .toList();
            helper.assertTrue(wrong.isEmpty(), wrong.size() + " blocks of the house differ from the template: "
                    + wrong.stream().limit(4).toList());
            villages(helper).remove(village.id());
            builder.discard();
        });
    }

    /** Live properties villagers and redstone change on their own (doors opened, beds slept in). */
    private static final List<Property<?>> LIVE = List.of(BlockStateProperties.OPEN, BlockStateProperties.POWERED,
            BlockStateProperties.OCCUPIED);

    private static boolean sameBuild(BlockState actual, BlockState expected) {
        return actual.getBlock() == expected.getBlock() && actual.getProperties().stream()
                .filter(property -> !LIVE.contains(property))
                .allMatch(property -> actual.getValue(property).equals(expected.getValue(property)));
    }

    /** Placement rules, one block each: turning, never overwriting builds, clearing, filling. */
    static void constructionTurnsBlocksAndRespectsBuilds(GameTestHelper helper) {
        var level = helper.getLevel();
        var house = new TemplateBlueprints(level.getServer()).find(HOUSE).orElseThrow();
        var blueprint = house.blueprint();
        var world = new LevelConstruction(level, new TemplateBlueprints(level.getServer()));
        var stairs = blueprint.placements().stream()
                .filter(placement -> house.palette().get(placement.state()).is(Blocks.OAK_STAIRS))
                .filter(placement -> house.palette().get(placement.state()).getValue(StairBlock.FACING) == Direction.EAST)
                .findFirst().orElseThrow();
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(7, 0, 0))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));

        // A quarter turn clockwise turns east-facing stairs to face south.
        var turned = helper.absolutePos(new BlockPos(1, 1, 0));
        expect(helper, world.place(position(turned), blueprint, stairs, 1), ConstructionWorld.Result.PLACED);
        helper.assertTrue(level.getBlockState(turned).getValue(StairBlock.FACING) == Direction.SOUTH,
                "stairs should turn with the building, got " + level.getBlockState(turned));
        expect(helper, world.place(position(turned), blueprint, stairs, 1), ConstructionWorld.Result.UNCHANGED);

        // Someone else's planks are never replaced nor cleared.
        var built = helper.absolutePos(new BlockPos(3, 1, 0));
        level.setBlockAndUpdate(built, Blocks.OAK_PLANKS.defaultBlockState());
        expect(helper, world.place(position(built), blueprint, stairs, 0), ConstructionWorld.Result.SKIPPED);
        expect(helper, world.place(position(built), blueprint, air(), 0), ConstructionWorld.Result.SKIPPED);
        helper.assertTrue(level.getBlockState(built).is(Blocks.OAK_PLANKS), "a build in the way must stay");

        // Natural ground and plants are cleared; holes under the lot are filled with soil.
        var grass = helper.absolutePos(new BlockPos(5, 0, 0));
        expect(helper, world.place(position(grass), blueprint, air(), 0), ConstructionWorld.Result.PLACED);
        helper.assertTrue(level.getBlockState(grass).isAir(), "natural ground should be cleared");
        expect(helper, world.place(position(grass), blueprint, fill(), 0), ConstructionWorld.Result.PLACED);
        helper.assertTrue(level.getBlockState(grass).is(Blocks.DIRT), "a hole should be filled with dirt");
        helper.succeed();
    }

    /**
     * A finished house gets a footpath from its door to the plaza, round the shed in the way and
     * never through it; a house whose door opens onto the plaza needs none.
     */
    static void aFinishedHouseGetsAFootpathToThePlaza(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(23, ROOF, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(23, 0, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        var village = foundVillage(helper);
        var house = lot(helper, ResourceId.parse("house"), new BlockPos(2, 0, 2), 5, 5);
        var shed = lot(helper, ResourceId.parse("shed"), new BlockPos(2, 0, 9), 9, 2);
        village.plan().add(house);
        village.plan().add(shed);
        helper.setBlock(new BlockPos(4, 1, 6), Blocks.OAK_DOOR.defaultBlockState()
                .setValue(DoorBlock.FACING, Direction.SOUTH).setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        helper.setBlock(new BlockPos(4, 2, 6), Blocks.OAK_DOOR.defaultBlockState()
                .setValue(DoorBlock.FACING, Direction.SOUTH).setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));

        int laid = new LevelFootpaths(helper.getLevel()).connect(village, house, Optional.empty());

        helper.assertTrue(laid >= 5, "the house should get a footpath, laid " + laid);
        helper.assertBlockPresent(Blocks.DIRT_PATH, new BlockPos(4, 0, 7));
        BlockPos.betweenClosed(new BlockPos(2, 0, 9), new BlockPos(10, 0, 10)).forEach(pos ->
                helper.assertTrue(!helper.getBlockState(pos).is(Blocks.DIRT_PATH), "the path must go round the shed: " + pos));
        var plaza = lot(helper, ResourceId.parse("stall"), new BlockPos(9, 0, 12), 2, 2);
        helper.assertTrue(new LevelFootpaths(helper.getLevel()).connect(village, plaza, Optional.empty()) == 0,
                "a stall on the plaza needs no footpath");
        villages(helper).remove(village.id());
        helper.succeed();
    }

    private static Lot lot(GameTestHelper helper, ResourceId building, BlockPos corner, int width, int depth) {
        var at = helper.absolutePos(corner);
        return new Lot(building, new Position(at.getX(), at.getY(), at.getZ()), width, depth);
    }

    private static void expect(GameTestHelper helper, ConstructionWorld.Result actual, ConstructionWorld.Result expected) {
        helper.assertTrue(actual == expected, "expected " + expected + ", got " + actual);
    }

    private static Placement air() {
        return new Placement(0, 0, 0, Placement.NO_STATE, Placement.Kind.AIR);
    }

    private static Placement fill() {
        return new Placement(0, -1, 0, Placement.NO_STATE, Placement.Kind.FILL);
    }

    private static Position position(BlockPos pos) {
        return new Position(pos.getX(), pos.getY(), pos.getZ());
    }

    private static Village foundVillage(GameTestHelper helper) {
        var level = helper.getLevel();
        var center = SettlementScanner.position(helper.absolutePos(CENTER));
        var village = Village.found(new VillageId(UUID.randomUUID()), VillageSite.at(center, Landscape.PLAINS),
                "Obras Teste", level.getSeed(), level.getGameTime());
        villages(helper).save(village);
        return village;
    }
}
