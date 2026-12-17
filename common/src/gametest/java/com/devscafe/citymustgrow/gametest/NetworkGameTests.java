package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.executeAt;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.network.LevelRoadGround;
import com.devscafe.citymustgrow.common.network.LevelRoads;
import com.devscafe.citymustgrow.common.persistence.NetworkSavedData;
import com.devscafe.citymustgrow.core.app.RoadDressings;
import com.devscafe.citymustgrow.core.building.Placement;
import com.devscafe.citymustgrow.core.network.Link;
import com.devscafe.citymustgrow.core.network.Road;
import com.devscafe.citymustgrow.core.network.RoadGround.Ground;
import com.devscafe.citymustgrow.core.network.RoadPlanner;
import com.devscafe.citymustgrow.core.network.RoadPoint;
import com.devscafe.citymustgrow.core.network.VillageNetwork;
import com.devscafe.citymustgrow.core.structure.Role;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * The village network in a running server: two named villages trade through the debug commands
 * (goods leave one stock, travel, and reach the other, none lost on the way), and roads are planned
 * round water and laid as dirt paths only on natural soil, never on anything built.
 */
final class NetworkGameTests {

    /** Far from the test grid and from other tests' far-away villages, so no one else is a neighbour. */
    private static final BlockPos FAR = new BlockPos(300_000, 0, 7_000);
    private static final int APART = 200;
    private static final ResourceId BREAD = ResourceId.parse("bread");
    /** The barrier roof sits right above the 6-high plan_area structure. */
    private static final int ROOF = 6;

    private NetworkGameTests() {
    }

    static void caravansCarrySurplusToAHungryNeighbour(GameTestHelper helper) {
        var tag = UUID.randomUUID().toString().substring(0, 8);
        var granaryPos = helper.absolutePos(BlockPos.ZERO).offset(FAR);
        var hamletPos = granaryPos.offset(APART, 0, 0);
        executeAt(helper, granaryPos, "citymustgrow debug found Celeiro " + tag);
        executeAt(helper, hamletPos, "citymustgrow debug found Aldeola " + tag);
        executeAt(helper, granaryPos, "citymustgrow debug give minecraft:bread 200");
        var granary = village(helper, "Celeiro " + tag);
        var hamlet = village(helper, "Aldeola " + tag);
        // Forced villages start with the founding stock, bread included: the hamlet is hungry only without it.
        hamlet.stockpile().tryWithdraw(BREAD, hamlet.stockpile().amount(BREAD));
        granary.stockpile().tryWithdraw(BREAD, granary.stockpile().amount(BREAD) - 200);
        var network = network(helper);

        helper.assertTrue(executeAt(helper, granaryPos, "citymustgrow debug network") == 1,
                "the hamlet, " + APART + " blocks away, should be the granary's only neighbour");
        helper.assertTrue(executeAt(helper, granaryPos, "citymustgrow debug network trade") == 1,
                "the granary should send one caravan");
        long carried = network.caravans().stream()
                .filter(caravan -> caravan.from().equals(granary.id()) && caravan.to().equals(hamlet.id()))
                .mapToLong(caravan -> caravan.goods().getOrDefault(BREAD, 0L))
                .sum();
        helper.assertTrue(carried > 0 && granary.stockpile().amount(BREAD) == 200 - carried
                        && hamlet.stockpile().amount(BREAD) == 0,
                "bread should be on the road, not in either stock: carried " + carried + ", granary "
                        + granary.stockpile().snapshot() + ", hamlet " + hamlet.stockpile().snapshot());

        helper.assertTrue(executeAt(helper, hamletPos, "citymustgrow debug network arrive") == 1,
                "the caravan should arrive at the hamlet");
        helper.assertTrue(hamlet.stockpile().amount(BREAD) == carried && granary.stockpile().amount(BREAD) == 200 - carried,
                "all the bread carried should reach the hamlet: " + hamlet.stockpile().snapshot());
        helper.assertTrue(network.caravans().stream().noneMatch(caravan -> caravan.involves(granary.id())),
                "no caravan should be left on the road");
        helper.assertTrue(network.affinity(Link.between(granary.id(), hamlet.id())) == 1,
                "a delivered caravan should make the villages friendlier");

        network.forget(granary.id());
        network.forget(hamlet.id());
        villages(helper).remove(granary.id());
        villages(helper).remove(hamlet.id());
        helper.succeed();
    }

    /**
     * A lake across the straight line between two village centers: the planned road goes round it.
     * Then a road laid across planks, cobblestone, sand, a flower and water turns only the bare
     * grass into dirt path.
     */
    static void roadsGoRoundWaterAndPaveOnlyNaturalSoil(GameTestHelper helper) {
        clearRoof(helper);
        floor(helper, 0, 23, 0, 23, Blocks.GRASS_BLOCK);
        // 11 wide along the road: more than a bridge spans (8), so the road must go round.
        floor(helper, 6, 16, 5, 17, Blocks.WATER);
        var from = helper.absolutePos(new BlockPos(2, 0, 11));
        var to = helper.absolutePos(new BlockPos(21, 0, 11));
        var level = helper.getLevel();

        var road = new RoadPlanner(RoadPlanner.Settings.defaults())
                .plan(position(from), position(to), new LevelRoadGround(level))
                .orElseThrow(() -> helper.assertionException(Component.literal("there is a way round the lake")));
        road.columns().forEach(point -> helper.assertTrue(
                !level.getBlockState(new BlockPos(point.x(), from.getY(), point.z())).is(Blocks.WATER),
                "the road should not cross the lake at " + point));

        // A second road, straight across a row of everything a road must respect.
        var kept = Map.<Integer, Block>of(4, Blocks.OAK_PLANKS, 8, Blocks.COBBLESTONE, 12, Blocks.SAND, 16, Blocks.WATER);
        kept.forEach((x, block) -> helper.setBlock(new BlockPos(x, 0, 2), block));
        helper.setBlock(new BlockPos(18, 1, 2), Blocks.POPPY);
        helper.setBlock(new BlockPos(6, 1, 2), Blocks.SHORT_GRASS);
        var row = new Road(List.of(point(helper, 2, 2), point(helper, 21, 2)));
        var roads = new LevelRoads(level);
        row.columns().forEach(roads::pave);

        kept.forEach((x, block) -> helper.assertTrue(helper.getBlockState(new BlockPos(x, 0, 2)).is(block),
                block.getName().getString() + " at x " + x + " should be left as it is"));
        helper.assertTrue(helper.getBlockState(new BlockPos(18, 1, 2)).is(Blocks.POPPY)
                && helper.getBlockState(new BlockPos(18, 0, 2)).is(Blocks.GRASS_BLOCK), "a flower bed is not trampled");
        helper.assertTrue(helper.getBlockState(new BlockPos(6, 0, 2)).is(Blocks.DIRT_PATH)
                && helper.getBlockState(new BlockPos(6, 1, 2)).isAir(), "short grass is trampled and the soil paved");
        IntStream.of(2, 3, 10, 14, 20).forEach(x -> IntStream.of(1, 2, 3).forEach(z -> helper.assertTrue(
                helper.getBlockState(new BlockPos(x, 0, z)).is(Blocks.DIRT_PATH),
                "bare grass at " + x + " " + z + " should be a three-wide dirt path")));
        helper.assertTrue(helper.getBlockState(new BlockPos(10, 0, 4)).is(Blocks.GRASS_BLOCK),
                "the road should stay three blocks wide");
        helper.succeed();
    }

    /** Each kind of ground, one column each, as the road planner sees it through {@link LevelRoadGround}. */
    static void roadGroundTellsOpenFromRoughOrWet(GameTestHelper helper) {
        clearRoof(helper);
        var expectations = Map.ofEntries(
                Map.entry(Blocks.GRASS_BLOCK, Ground.OPEN), Map.entry(Blocks.DIRT_PATH, Ground.OPEN),
                Map.entry(Blocks.SAND, Ground.OPEN), Map.entry(Blocks.STONE, Ground.OPEN),
                Map.entry(Blocks.GRAVEL, Ground.OPEN), Map.entry(Blocks.WATER, Ground.WATER),
                Map.entry(Blocks.LAVA, Ground.LAVA), Map.entry(Blocks.OAK_PLANKS, Ground.ROUGH),
                Map.entry(Blocks.OAK_LOG, Ground.ROUGH), Map.entry(Blocks.COBBLESTONE, Ground.ROUGH));
        var ground = new LevelRoadGround(helper.getLevel());
        var x = new int[] {2};
        expectations.forEach((block, expected) -> {
            var column = new BlockPos(x[0], 0, 2);
            x[0] += 2;
            helper.setBlock(column, block);
            var absolute = helper.absolutePos(column);
            var read = ground.cell(absolute.getX(), absolute.getZ());
            helper.assertTrue(read.ground() == expected && read.y() == absolute.getY(),
                    block.getName().getString() + " should read as " + expected + " at " + absolute.getY() + ", got " + read);
        });
        helper.succeed();
    }

    /**
     * A road surveys a stone wall as something built, not as land at the height of its walk; a
     * shallow paving, natural rock and a road's own blocks are land.
     */
    static void aRoadReadsAStoneWallAsBuiltNotAsLand(GameTestHelper helper) {
        clearRoof(helper);
        floor(helper, 0, 23, 0, 23, Blocks.GRASS_BLOCK);
        var level = helper.getLevel();
        for (int y = 1; y <= 4; y++) {
            helper.setBlock(new BlockPos(4, y, 4), Blocks.COBBLESTONE);
            helper.setBlock(new BlockPos(12, y, 4), Blocks.ANDESITE);
            helper.setBlock(new BlockPos(16, y, 4), Blocks.STONE_BRICKS);
        }
        helper.setBlock(new BlockPos(8, 1, 4), Blocks.STONE_BRICKS);
        var wallTop = helper.absolutePos(new BlockPos(4, 4, 4));
        var paved = helper.absolutePos(new BlockPos(8, 1, 4));
        var rock = helper.absolutePos(new BlockPos(12, 4, 4));
        var ownTop = helper.absolutePos(new BlockPos(16, 4, 4));
        var roads = new LevelRoads(level);
        var survey = roads.survey(pos -> pos == ownTop.asLong());

        var wall = survey.cell(wallTop.getX(), wallTop.getZ());
        var street = survey.cell(paved.getX(), paved.getZ());
        var hill = survey.cell(rock.getX(), rock.getZ());
        var own = survey.cell(ownTop.getX(), ownTop.getZ());
        floor(helper, 0, 23, 0, 23, Blocks.GRASS_BLOCK);
        BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(23, 5, 23)).forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));

        helper.assertTrue(wall.ground() == Ground.UNKNOWN, "a cobblestone wall is built, not land: " + wall);
        helper.assertTrue(street.ground() == Ground.OPEN && street.y() == paved.getY(), "a paving on the ground is land: " + street);
        helper.assertTrue(hill.ground() == Ground.OPEN && hill.y() == rock.getY(), "natural rock is land: " + hill);
        helper.assertTrue(own.ground() == Ground.OPEN && own.y() == ownTop.getY(), "a road's own blocks are land: " + own);
        helper.succeed();
    }

    /** A road dressed again changes its own blocks (a timber deck into stone), and only its own. */
    static void aRoadReplacesWhatItLaidButNothingElse(GameTestHelper helper) {
        clearRoof(helper);
        floor(helper, 0, 23, 0, 23, Blocks.GRASS_BLOCK);
        var level = helper.getLevel();
        var mine = helper.absolutePos(new BlockPos(6, 1, 6));
        var theirs = helper.absolutePos(new BlockPos(8, 1, 6));
        helper.setBlock(new BlockPos(6, 1, 6), Blocks.SPRUCE_PLANKS);
        helper.setBlock(new BlockPos(8, 1, 6), Blocks.SPRUCE_PLANKS);
        var stone = Optional.of(ResourceId.parse("minecraft:stone_bricks"));
        var works = List.of(
                new RoadDressings.Work(mine.getX(), mine.getY(), mine.getZ(), Role.DECK, "minecraft:stone_bricks", Placement.Kind.SOLID, stone),
                new RoadDressings.Work(theirs.getX(), theirs.getY(), theirs.getZ(), Role.DECK, "minecraft:stone_bricks", Placement.Kind.SOLID, stone));
        var told = new java.util.ArrayList<BlockPos>();

        int laid = new LevelRoads(level).lay(works, item -> true, mine::equals, told::add);
        boolean mineChanged = level.getBlockState(mine).is(Blocks.STONE_BRICKS);
        boolean theirsKept = level.getBlockState(theirs).is(Blocks.SPRUCE_PLANKS);
        BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(23, 2, 23)).forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));

        helper.assertTrue(laid == 1 && mineChanged, "the road's own timber gives way to stone, laid " + laid);
        helper.assertTrue(theirsKept, "planks the road did not lay are left as they are");
        helper.assertTrue(told.equals(List.of(mine)), "the block laid is remembered: " + told);
        helper.succeed();
    }

    /**
     * A river four blocks wide across the whole ground: the planned road bridges it (no way round),
     * and paving lays an oak plank deck on the water, each patch of deck paid for (one log lays a
     * column and its neighbours, so a three-wide deck costs about a log every other column).
     */
    static void roadsBridgeARiverWithPlanksPaidByTheVillages(GameTestHelper helper) {
        clearRoof(helper);
        floor(helper, 0, 23, 0, 23, Blocks.GRASS_BLOCK);
        floor(helper, 10, 13, 0, 23, Blocks.WATER);
        var from = helper.absolutePos(new BlockPos(2, 0, 11));
        var to = helper.absolutePos(new BlockPos(21, 0, 11));
        var level = helper.getLevel();

        var road = new RoadPlanner(RoadPlanner.Settings.defaults())
                .plan(position(from), position(to), new LevelRoadGround(level))
                .orElseThrow(() -> helper.assertionException(Component.literal("a road should bridge the river")));
        var paid = new int[] {0};
        var roads = new LevelRoads(level);
        road.columns().forEach(point -> roads.pave(point, () -> {
            paid[0]++;
            return true;
        }));

        var deck = road.columns().stream()
                .filter(point -> level.getBlockState(new BlockPos(point.x(), from.getY(), point.z())).is(Blocks.OAK_PLANKS))
                .count();
        helper.assertTrue(deck >= 4, "the river should be bridged with planks, deck columns " + deck);
        helper.assertTrue(paid[0] > 0 && paid[0] <= deck, "the deck should be paid for, " + paid[0] + " logs for "
                + deck + " columns");
        helper.assertTrue(helper.getBlockState(new BlockPos(11, 0, 0)).is(Blocks.WATER), "the river flows on off the road");
        helper.succeed();
    }

    private static Village village(GameTestHelper helper, String name) {
        return villages(helper).all().stream().filter(village -> village.name().equals(name)).findFirst()
                .orElseThrow(() -> helper.assertionException(Component.literal("no village " + name)));
    }

    private static VillageNetwork network(GameTestHelper helper) {
        return helper.getLevel().getServer().overworld().getDataStorage().computeIfAbsent(NetworkSavedData.TYPE).network();
    }

    private static void clearRoof(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(23, ROOF, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
    }

    private static void floor(GameTestHelper helper, int x0, int x1, int z0, int z1, Block block) {
        BlockPos.betweenClosed(new BlockPos(x0, 0, z0), new BlockPos(x1, 0, z1))
                .forEach(pos -> helper.setBlock(pos.immutable(), block));
    }

    private static Position position(BlockPos pos) {
        return new Position(pos.getX(), pos.getY(), pos.getZ());
    }

    private static RoadPoint point(GameTestHelper helper, int x, int z) {
        var absolute = helper.absolutePos(new BlockPos(x, 0, z));
        return new RoadPoint(absolute.getX(), absolute.getZ());
    }
}
