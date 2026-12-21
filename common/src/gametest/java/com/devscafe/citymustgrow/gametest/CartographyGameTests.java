package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.executeAt;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.garrisoned;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.defense.VillageOutline;
import com.devscafe.citymustgrow.common.work.LevelCartography;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.defense.Walls;
import com.devscafe.citymustgrow.core.rules.VillageWork;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import com.devscafe.citymustgrow.core.village.WallExpansions;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;

/**
 * The cartographer's works: once the village has its town hall, a wall round it (a palisade for
 * a young village), column by column on natural ground and paid from the stock, the gateways and
 * the ways that cross it left open; and a plank bridge where water cuts a house off from the plaza.
 */
final class CartographyGameTests {

    private static final int ROOF = 12;
    private static final ResourceId OAK = ResourceId.parse("oak_log");
    /** The defense arena: 48 wide, its roof this high. */
    private static final int BIG = 47;
    private static final int BIG_ROOF = 8;

    private CartographyGameTests() {
    }

    static void theCartographerWallsTheVillageAndLeavesItsWaysOpen(GameTestHelper helper) {
        clearRoofAndGrass(helper);
        var center = new BlockPos(12, 1, 12);
        var village = village(helper, center);
        // The wall alone: a town also dresses its main street, whose free works (ground to clear on
        // its way to the gates, past the arena) would come first wherever a neighbouring test stands.
        var cartography = new LevelCartography(helper.getLevel()).orderedBy((asked, work) -> work == VillageWork.WALL);
        var near = helper.absolutePos(center);

        helper.assertTrue(cartography.next(village, near).isEmpty(), "no wall before the town hall");
        addLot(helper, village, VillageLevel.TOWN_HALL, new BlockPos(11, 0, 11), 3);
        village.raiseLevel(VillageLevel.VILLAGE);
        village.stockpile().deposit(OAK, 4);
        helper.assertTrue(cartography.next(village, near).isEmpty(), "no wall before the village is a town");
        helper.assertTrue(!cartography.wallClosed(village), "nor is a wall never begun closed");
        village.raiseLevel(VillageLevel.TOWN);
        village.stockpile().withdrawUpTo(OAK, 4);
        helper.assertTrue(cartography.next(village, near).isEmpty(), "no wall without logs to build it");
        village.stockpile().deposit(OAK, 4);

        // A way crossing the ring stays open.
        var ring = Walls.outline(VillageOutline.points(helper.getLevel(), village), village.site().center());
        var crossing = ring.getFirst();
        var crossingGround = new BlockPos(crossing.x(), helper.absolutePos(BlockPos.ZERO).getY(), crossing.z());
        helper.getLevel().setBlockAndUpdate(crossingGround, Blocks.DIRT_PATH.defaultBlockState());
        helper.assertTrue(!cartography.build(village, new Position(crossing.x(), crossingGround.getY() + 1, crossing.z())),
                "a way through the ring is never walled");

        var first = cartography.next(village, near).orElseThrow(
                () -> helper.assertionException(Component.literal("a young village with logs walls itself")));
        // On the whole ring: where a neighbouring test's ways cross it too, the gates are theirs and the axes are walled.
        var whole = Walls.outline(VillageOutline.points(helper.getLevel(), village), village.site().center(), false);
        helper.assertTrue(whole.contains(new Position(first.x(), 0, first.z())), "the wall runs on the ring: " + first);
        helper.assertTrue(cartography.build(village, first), "the cartographer lays the column");
        var placed = new BlockPos(first.x(), first.y(), first.z());
        helper.assertTrue(helper.getLevel().getBlockState(placed).is(Blocks.OAK_LOG)
                && helper.getLevel().getBlockState(placed.above()).is(Blocks.OAK_LOG), "a young village's wall is a palisade of logs");
        helper.assertTrue(helper.getLevel().getBlockState(placed.above(2)).is(Blocks.OAK_FENCE) == Walls.stake(first.x(), first.z()),
                "with a stake on top every other column");
        helper.assertTrue(village.stockpile().amount(OAK) == 2, "each column is paid from the stock: two logs");
        helper.assertTrue(!cartography.build(village, first), "a column is built once");

        var second = cartography.next(village, placed).orElseThrow();
        helper.assertTrue(!second.equals(first), "the next column is another one");
        helper.assertTrue(cartography.build(village, second) && village.stockpile().amount(OAK) == 0, "the second is paid too");
        helper.assertTrue(cartography.next(village, near).isEmpty(), "out of logs, the village waits");

        // The village grows past its wall: the columns left inside come down, their logs back in stock.
        var far = helper.absolutePos(new BlockPos(30, 0, 30));
        village.plan().add(new Lot(ResourceId.parse("house"), new Position(far.getX(), far.getY(), far.getZ()), 3, 3));
        var grownWall = Walls.outline(VillageOutline.points(helper.getLevel(), village), village.site().center());
        new LevelCartography(helper.getLevel()).next(village, near);
        long refunded = 0;
        for (var column : java.util.List.of(first, second)) {
            boolean stays = grownWall.contains(new Position(column.x(), 0, column.z()));
            boolean standing = helper.getLevel().getBlockState(new BlockPos(column.x(), column.y(), column.z())).is(Blocks.OAK_LOG);
            helper.assertTrue(stays == standing, "a column stays only while the wall runs there: " + column);
            refunded += stays ? 0 : 2;
        }
        helper.assertTrue(village.stockpile().amount(OAK) == refunded, "the logs of the columns taken down are back in stock");
        villages(helper).remove(village.id());
        helper.succeed();
    }

    /**
     * RP.6: a walled town rebuilds the palisade it raised as a town in whole blocks of cobblestone,
     * four high, its logs back in stock; and the walk on top never drops more than a block: a
     * column below a step of two stands a block higher.
     */
    static void theWallIsReinforcedInStoneAndRaisedOnSteps(GameTestHelper helper) {
        // The big arena: the ring, a dozen blocks round the hall, stays inside it.
        BlockPos.betweenClosed(new BlockPos(0, BIG_ROOF, 0), new BlockPos(BIG, BIG_ROOF, BIG))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(BIG, 0, BIG))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        var level = helper.getLevel();
        var center = new BlockPos(24, 1, 24);
        var village = village(helper, center);
        addLot(helper, village, VillageLevel.TOWN_HALL, new BlockPos(23, 0, 23), 3);
        village.raiseLevel(VillageLevel.TOWN);
        var ring = Walls.outline(VillageOutline.points(level, village), village.site().center());
        // Neighbouring tests' beds may pull the ring out of this arena: work on a run inside it.
        var min = helper.absolutePos(BlockPos.ZERO);
        java.util.function.Predicate<Position> inside = column -> column.x() > min.getX() + 1 && column.x() < min.getX() + BIG - 1
                && column.z() > min.getZ() && column.z() < min.getZ() + BIG;
        var ringSet = java.util.Set.copyOf(ring);
        // Three neighbouring columns of the ring, side by side.
        var low = ring.stream().filter(inside).filter(column -> ringSet.contains(new Position(column.x() + 1, 0, column.z()))
                        && ringSet.contains(new Position(column.x() - 1, 0, column.z())))
                .findFirst().orElseThrow(() -> helper.assertionException(Component.literal("no straight run in " + ring)));
        var high = new Position(low.x() + 1, 0, low.z());
        var other = new Position(low.x() - 1, 0, low.z());
        var lowSpot = top(level, low);
        var otherSpot = top(level, other);
        var otherAt = new Position(otherSpot.getX(), otherSpot.getY(), otherSpot.getZ());
        // The town's palisade where the ring runs.
        village.stockpile().deposit(OAK, 2);
        helper.assertTrue(new LevelCartography(level).build(village, otherAt) && level.getBlockState(otherSpot).is(Blocks.OAK_LOG),
                "a town's wall is a palisade");
        // The town grows into a walled town; and the ground is two blocks higher under the next column.
        village.raiseLevel(VillageLevel.WALLED_TOWN);
        level.setBlockAndUpdate(top(level, high), Blocks.GRASS_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(top(level, high), Blocks.GRASS_BLOCK.defaultBlockState());
        var cobblestone = ResourceId.parse("cobblestone");
        village.stockpile().deposit(cobblestone, 3);
        // Only its wall: a walled town paves its main street in cobblestone too.
        var cartography = new LevelCartography(level).orderedBy((asked, work) -> work == VillageWork.WALL);

        helper.assertTrue(cartography.next(village, otherSpot).isEmpty(), "a column of four blocks is not begun with three");
        village.stockpile().deposit(cobblestone, 17);
        helper.assertTrue(cartography.build(village, otherAt), "the palisade is rebuilt in stone");
        for (int up = 0; up < Walls.RAMPART; up++) {
            helper.assertTrue(isCobblestone(level.getBlockState(otherSpot.above(up))),
                    "a walled town's wall is whole blocks of cobblestone, four high: " + level.getBlockState(otherSpot.above(up)));
        }
        helper.assertTrue(level.getBlockState(otherSpot.above(Walls.RAMPART)).isAir(), "and no higher on level ground");
        helper.assertTrue(village.stockpile().amount(OAK) == 2, "the palisade's logs are back in stock (its stake was cut from them)");
        helper.assertTrue(village.stockpile().amount(cobblestone) == 20 - Walls.RAMPART, "a block, a cobblestone");
        helper.assertTrue(!cartography.build(village, otherAt), "a column is built once");

        helper.assertTrue(cartography.build(village, new Position(lowSpot.getX(), lowSpot.getY(), lowSpot.getZ())),
                "the column below the step is built");
        helper.assertTrue(level.getBlockState(lowSpot.above(Walls.RAMPART)).is(Blocks.COBBLESTONE)
                        && level.getBlockState(lowSpot.above(Walls.RAMPART + 1)).isAir(),
                "the column below a step of two stands a block higher, so the walk drops one block only");
        helper.assertTrue(village.stockpile().amount(cobblestone) == 20 - 2 * Walls.RAMPART - 1, "and costs a block more");
        villages(helper).remove(village.id());
        helper.succeed();
    }

    /**
     * A walled town by the sea: the wall is raised on the land side only, never in the water; it
     * has stairs up to its walk; and a spot nobody could get to is left for later instead of
     * holding the cartographer.
     */
    static void theWallLeavesTheSeaOpenAndHasStairsUpToItsWalk(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(BIG, BIG_ROOF, BIG))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(BIG, 0, BIG))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        // The sea, east of the village.
        int shore = 31;
        BlockPos.betweenClosed(new BlockPos(shore, 0, 0), new BlockPos(BIG, 0, BIG))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.WATER));
        var level = helper.getLevel();
        var center = new BlockPos(24, 1, 24);
        var village = village(helper, center);
        addLot(helper, village, VillageLevel.TOWN_HALL, new BlockPos(23, 0, 23), 3);
        village.raiseLevel(VillageLevel.WALLED_TOWN);
        var cobblestone = ResourceId.parse("cobblestone");
        long stocked = 4_000;
        village.stockpile().deposit(cobblestone, stocked);
        var cartography = new LevelCartography(level).orderedBy((asked, work) -> work == VillageWork.WALL);
        var near = helper.absolutePos(center);
        var min = helper.absolutePos(BlockPos.ZERO);
        var max = helper.absolutePos(new BlockPos(BIG, 0, BIG));
        java.util.function.Predicate<Position> inArena = at -> at.x() >= Math.min(min.getX(), max.getX())
                && at.x() <= Math.max(min.getX(), max.getX()) && at.z() >= Math.min(min.getZ(), max.getZ())
                && at.z() <= Math.max(min.getZ(), max.getZ());

        // Everything the cartographer finds to do in the arena is done; what is beyond it (a
        // neighbouring test's beds may pull the ring out) is given up, and it goes on with the rest.
        int beyond = 0;
        int laid = 0;
        for (int turn = 0; turn < 6_000; turn++) {
            var spot = cartography.next(village, near);
            if (spot.isEmpty()) {
                break;
            }
            if (!inArena.test(spot.get())) {
                cartography.giveUp(village, spot.get());
                beyond++;
                continue;
            }
            if (!cartography.build(village, spot.get())) {
                var at = new BlockPos(spot.get().x(), spot.get().y(), spot.get().z());
                throw helper.assertionException(Component.literal("the cartographer could not build where it was sent: " + spot.get()
                        + " (arena from " + min + "), " + level.getBlockState(at) + " on " + level.getBlockState(at.below())
                        + " on " + level.getBlockState(at.below(2)) + ", stairs " + cartography.stairsOf(village) + ", "
                        + cartography.wallReport(village) + ", stock " + village.stockpile().amount(cobblestone)));
            }
            laid++;
        }
        helper.assertTrue(cartography.next(village, near).isEmpty(), "the work should end: " + laid + " laid, " + beyond + " given up");

        var ring = Walls.outline(VillageOutline.points(level, village), village.site().center());
        long walled = 0;
        long wet = 0;
        for (var column : ring) {
            if (!inArena.test(column)) {
                continue;
            }
            var floor = new BlockPos(column.x(), min.getY() + 1, column.z());
            boolean sea = !level.getFluidState(floor.below()).isEmpty();
            if (sea) {
                wet++;
                helper.assertTrue(level.getBlockState(floor).isAir(), "nothing is built in the water: " + level.getBlockState(floor)
                        + " at " + column);
            } else {
                walled++;
                helper.assertTrue(level.getBlockState(floor).is(Blocks.COBBLESTONE)
                                && level.getBlockState(floor.above(Walls.RAMPART - 1)).is(Blocks.COBBLESTONE)
                                && level.getBlockState(floor.above(Walls.RAMPART)).isAir(),
                        "the land side is walled four blocks high: " + level.getBlockState(floor) + " at " + column);
            }
        }
        helper.assertTrue(walled >= 30 && wet >= 10, "the ring should run on land and in the sea: " + walled + " walled, " + wet + " wet");

        // The stairs: each a flight going in from the wall, one block lower each step, the last on the ground.
        var stairs = cartography.stairsOf(village).stream().filter(stair -> inArena.test(stair.wall())
                && stair.cells().stream().allMatch(inArena)).toList();
        helper.assertTrue(!stairs.isEmpty(), "a wall of whole blocks has stairs up to it");
        for (var stair : stairs) {
            helper.assertTrue(stair.steps() == Walls.RAMPART, "a step for each block of the wall: " + stair);
            for (int step = 1; step <= stair.steps(); step++) {
                var cell = stair.cell(step);
                var block = new BlockPos(cell.x(), min.getY() + 1 + Walls.RAMPART - step, cell.z());
                var state = level.getBlockState(block);
                helper.assertTrue(state.is(Blocks.COBBLESTONE_STAIRS) && level.getBlockState(block.above()).isAir()
                                && state.getValue(net.minecraft.world.level.block.StairBlock.FACING).getStepX() == -stair.dx()
                                && state.getValue(net.minecraft.world.level.block.StairBlock.FACING).getStepZ() == -stair.dz(),
                        "step " + step + " of " + stair + " should be a stair rising towards the wall, not " + state);
                helper.assertTrue(step == stair.steps() || isCobblestone(level.getBlockState(block.below())),
                        "a step stands on whole blocks");
            }
        }
        long blocks = BlockPos.betweenClosedStream(new BlockPos(0, 1, 0), new BlockPos(BIG, BIG_ROOF, BIG))
                .map(helper::absolutePos)
                .filter(pos -> isCobblestone(level.getBlockState(pos)) || level.getBlockState(pos).is(Blocks.COBBLESTONE_STAIRS))
                .count();
        helper.assertTrue(stocked - village.stockpile().amount(cobblestone) == blocks,
                "a block, a cobblestone: " + blocks + " blocks, " + (stocked - village.stockpile().amount(cobblestone)) + " paid");
        helper.assertTrue(beyond > 0 || cartography.wallClosed(village), "with all of it built, the wall is closed");

        BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(BIG, BIG_ROOF - 1, BIG))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(BIG, 0, BIG))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        villages(helper).remove(village.id());
        helper.succeed();
    }

    /**
     * RP.3: the player marks a spot beyond the wall with {@code /citymustgrow wall expand}; the
     * wall is redrawn to take it in, and {@code wall clear} takes the mark away again.
     */
    static void thePlayerMovesTheWallOutWithAMark(GameTestHelper helper) {
        var level = helper.getLevel();
        var center = new BlockPos(24, 1, 24);
        var village = village(helper, center);
        addLot(helper, village, VillageLevel.TOWN_HALL, new BlockPos(23, 0, 23), 3);
        villages(helper).save(village);
        // Off the axes through the center, where the default ring leaves its gates.
        var spot = helper.absolutePos(center.offset(18, 0, 6));

        helper.assertTrue(executeAt(helper, spot, "citymustgrow wall expand") == 1, "the mark should be taken");
        var marked = villages(helper).find(village.id()).orElseThrow();
        helper.assertTrue(WallExpansions.marks(marked).size() == 1, "the village should keep the mark");
        var ring = Walls.outline(VillageOutline.points(level, marked), marked.site().center());
        helper.assertTrue(ring.stream().anyMatch(column -> column.z() == spot.getZ() && column.x() > spot.getX()),
                "the wall should run beyond the mark, ring " + ring);

        helper.assertTrue(executeAt(helper, spot, "citymustgrow wall clear") == 1, "the marks should be cleared");
        helper.assertTrue(WallExpansions.marks(villages(helper).find(village.id()).orElseThrow()).isEmpty(),
                "no mark should be left");
        villages(helper).remove(village.id());
        helper.succeed();
    }

    /** The first free block above the column's ground. */
    private static BlockPos top(net.minecraft.server.level.ServerLevel level, Position column) {
        return level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                new BlockPos(column.x(), level.getMinY(), column.z()));
    }

    static void theCartographerBridgesWaterAFootpathCannotWalkRound(GameTestHelper helper) {
        clearRoofAndGrass(helper);
        // A channel across the whole area, three wide: the house to the south, the plaza to the north.
        BlockPos.betweenClosed(new BlockPos(0, 0, 9), new BlockPos(23, 0, 11))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.WATER));
        var village = village(helper, new BlockPos(12, 1, 3));
        addLot(helper, village, ResourceId.parse("house"), new BlockPos(10, 0, 16), 3);
        addLot(helper, village, VillageLevel.TOWN_HALL, new BlockPos(1, 0, 1), 3);
        // Fields far either side: no walking round the channel's ends.
        var west = helper.absolutePos(new BlockPos(-40, 0, -40));
        village.plan().add(new Lot(ResourceId.parse("field"), new Position(west.getX(), west.getY(), west.getZ()), 40, 110));
        var east = helper.absolutePos(new BlockPos(24, 0, -40));
        village.plan().add(new Lot(ResourceId.parse("field"), new Position(east.getX(), east.getY(), east.getZ()), 40, 110));
        var cartography = new LevelCartography(helper.getLevel());
        var near = helper.absolutePos(new BlockPos(11, 1, 14));

        helper.assertTrue(cartography.next(village, near).isEmpty(), "no bridge without planks or logs");
        village.stockpile().deposit(ResourceId.parse("oak_planks"), 5);
        var deck = cartography.next(village, near).orElseThrow(
                () -> helper.assertionException(Component.literal("the channel should be bridged")));
        var deckPos = new BlockPos(deck.x(), deck.y(), deck.z());
        helper.assertTrue(helper.getLevel().getBlockState(deckPos).is(Blocks.WATER), "the deck goes on the water: " + deck);
        helper.assertTrue(cartography.build(village, deck), "the cartographer lays the deck");
        helper.assertTrue(helper.getLevel().getBlockState(deckPos).is(Blocks.OAK_PLANKS), "the deck is planks");
        helper.assertTrue(village.stockpile().amount(ResourceId.parse("oak_planks")) == 4, "a plank a column");
        for (int more = 0; more < 2; more++) {
            var next = cartography.next(village, deckPos).orElseThrow(
                    () -> helper.assertionException(Component.literal("the rest of the deck should follow")));
            helper.assertTrue(cartography.build(village, next), "the rest of the deck is laid");
        }
        for (int z = 9; z <= 11; z++) {
            var column = new BlockPos(deck.x(), deck.y(), helper.absolutePos(new BlockPos(0, 0, z)).getZ());
            helper.assertTrue(helper.getLevel().getBlockState(column).is(Blocks.OAK_PLANKS),
                    "the bridge spans the channel straight across: " + column);
        }
        villages(helper).remove(village.id());
        helper.succeed();
    }

    /**
     * Playtest: a village's paths came down to a river on both banks and stopped there. The
     * cartographer joins them with a bridge across where they come closest, though every building
     * has a way on its own bank.
     */
    static void theCartographerJoinsPathsThatARiverParts(GameTestHelper helper) {
        clearRoofAndGrass(helper);
        BlockPos.betweenClosed(new BlockPos(0, 0, 9), new BlockPos(23, 0, 11))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.WATER));
        // A vanilla village's path, one stretch each side of the water.
        BlockPos.betweenClosed(new BlockPos(12, 0, 0), new BlockPos(12, 0, 8))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.DIRT_PATH));
        BlockPos.betweenClosed(new BlockPos(14, 0, 12), new BlockPos(14, 0, 21))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.DIRT_PATH));
        var village = village(helper, new BlockPos(12, 1, 3));
        addLot(helper, village, VillageLevel.TOWN_HALL, new BlockPos(1, 0, 1), 3);
        var west = helper.absolutePos(new BlockPos(-40, 0, -40));
        village.plan().add(new Lot(ResourceId.parse("field"), new Position(west.getX(), west.getY(), west.getZ()), 40, 110));
        var east = helper.absolutePos(new BlockPos(24, 0, -40));
        village.plan().add(new Lot(ResourceId.parse("field"), new Position(east.getX(), east.getY(), east.getZ()), 40, 110));
        var cartography = new LevelCartography(helper.getLevel());
        village.stockpile().deposit(ResourceId.parse("oak_planks"), 5);

        var laid = new java.util.ArrayList<BlockPos>();
        var near = helper.absolutePos(new BlockPos(12, 1, 8));
        for (int column = 0; column < 3; column++) {
            var deck = cartography.next(village, near).orElseThrow(
                    () -> helper.assertionException(Component.literal("the river between the paths should be bridged, laid " + laid)));
            helper.assertTrue(cartography.build(village, deck), "the cartographer lays the deck at " + deck);
            laid.add(new BlockPos(deck.x(), deck.y(), deck.z()));
        }
        helper.assertTrue(cartography.next(village, near).isEmpty(), "a crossing of three columns, no more: " + laid);
        // Between the two paths (x 12 to 14), across the river (z 9 to 11): one column each row of water.
        var between = new java.util.HashMap<BlockPos, Integer>();
        for (int x = 12; x <= 14; x++) {
            for (int z = 9; z <= 11; z++) {
                between.put(helper.absolutePos(new BlockPos(x, 0, z)), z);
            }
        }
        helper.assertTrue(laid.stream().allMatch(between::containsKey)
                        && laid.stream().map(between::get).distinct().count() == 3,
                "the bridge spans the river from path to path, where they come closest: " + laid);
        villages(helper).remove(village.id());
        helper.succeed();
    }

    /** Cobblestone as a wall is built of it: weathered here and there, moss on it. */
    private static boolean isCobblestone(net.minecraft.world.level.block.state.BlockState state) {
        return state.is(Blocks.COBBLESTONE) || state.is(Blocks.MOSSY_COBBLESTONE);
    }

    private static void clearRoofAndGrass(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(23, ROOF, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(23, 0, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
    }

    /**
     * The wall is for standing on: when the alarm sounds, a walled town's archer goes to the foot
     * of the stairs, up them, and along the walk to a post on the wall; a plain guard stays below.
     */
    static void anArcherGoesUpTheStairsToAPostOnTheWall(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(BIG, BIG_ROOF, BIG))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(BIG, 0, BIG))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        var level = helper.getLevel();
        var center = new BlockPos(24, 1, 24);
        var village = village(helper, center);
        addLot(helper, village, VillageLevel.TOWN_HALL, new BlockPos(23, 0, 23), 3);
        village.raiseLevel(VillageLevel.WALLED_TOWN);
        village.stockpile().deposit(ResourceId.parse("cobblestone"), 4_000);
        villages(helper).save(village);
        var cartography = new LevelCartography(level).orderedBy((asked, work) -> work == VillageWork.WALL);
        var near = helper.absolutePos(center);
        var min = helper.absolutePos(BlockPos.ZERO);
        var max = helper.absolutePos(new BlockPos(BIG, 0, BIG));
        // Only what is in the arena is built (a neighbouring plot may pull the ring out of it).
        for (int turn = 0; turn < 6_000; turn++) {
            var spot = cartography.next(village, near);
            if (spot.isEmpty()) {
                break;
            }
            boolean inArena = spot.get().x() >= Math.min(min.getX(), max.getX()) && spot.get().x() <= Math.max(min.getX(), max.getX())
                    && spot.get().z() >= Math.min(min.getZ(), max.getZ()) && spot.get().z() <= Math.max(min.getZ(), max.getZ());
            if (!inArena || !cartography.build(village, spot.get())) {
                cartography.giveUp(village, spot.get());
            }
        }
        int walkY = min.getY() + 1 + Walls.RAMPART;
        var runtime = com.devscafe.citymustgrow.common.CityMustGrow.running().orElseThrow().runtime().orElseThrow()
                .dimension(level.dimension()).orElseThrow();
        var walk = runtime.physicalWork().wallWalk(village);
        helper.assertTrue(!walk.posts().isEmpty() && walk.posts().keySet().stream().allMatch(post -> post.y() == walkY),
                "a wall with its stairs built has posts on its walk: " + walk.posts().keySet());
        helper.assertTrue(walk.posts().values().stream().allMatch(way -> way.foot().y() == walkY - Walls.RAMPART
                        && way.head().y() == walkY), "each post has its way up, from the ground to the walk: " + walk.posts());

        var archer = hire(helper, village, center.offset(1, 0, 1), "citymustgrow:archer");
        var guard = hire(helper, village, center.offset(-1, 0, 1), "citymustgrow:guard");
        runtime.defense().soundAlarm(village);
        helper.runAfterDelay(100, () -> runtime.defense().soundAlarm(village));

        helper.succeedWhen(() -> {
            var at = archer.blockPosition();
            helper.assertTrue(at.getY() == walkY && walk.onWay(at) && walk.posts().keySet().stream()
                            .anyMatch(post -> Math.abs(post.x() - at.getX()) + Math.abs(post.z() - at.getZ()) <= 1),
                    "the archer should stand on a post of the wall's walk (y " + walkY + "), is at " + at + "; posts "
                            + walk.posts().keySet());
            helper.assertTrue(guard.blockPosition().getY() < walkY, "a plain guard does not go up: " + guard.blockPosition());
            archer.discard();
            guard.discard();
            BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(BIG, BIG_ROOF - 1, BIG))
                    .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
            villages(helper).remove(village.id());
        });
    }

    /**
     * {@code debug village wall}: the whole wall and its stairs at once and for nothing, in the
     * style of the village's level or of the level asked for; {@code wall remove} takes it down.
     */
    static void aDebugCommandRaisesTheWallAtOnceInTheStyleOfAnyLevel(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(BIG, BIG_ROOF, BIG))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(BIG, 0, BIG))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        var level = helper.getLevel();
        var center = new BlockPos(24, 1, 24);
        var village = village(helper, center);
        addLot(helper, village, VillageLevel.TOWN_HALL, new BlockPos(23, 0, 23), 3);
        village.raiseLevel(VillageLevel.WALLED_TOWN);
        villages(helper).save(village);
        var at = helper.absolutePos(center);
        var min = helper.absolutePos(BlockPos.ZERO);
        var max = helper.absolutePos(new BlockPos(BIG, 0, BIG));
        var runtime = com.devscafe.citymustgrow.common.CityMustGrow.running().orElseThrow().runtime().orElseThrow()
                .dimension(level.dimension()).orElseThrow();
        // The foot of every column of the ring that is in the arena.
        var feet = Walls.outline(VillageOutline.points(level, village), village.site().center()).stream()
                .filter(column -> column.x() >= Math.min(min.getX(), max.getX()) && column.x() <= Math.max(min.getX(), max.getX())
                        && column.z() >= Math.min(min.getZ(), max.getZ()) && column.z() <= Math.max(min.getZ(), max.getZ()))
                .map(column -> new BlockPos(column.x(), min.getY() + 1, column.z()))
                .toList();
        helper.assertTrue(feet.size() >= 30, "the ring should run through the arena: " + feet.size());
        // A palisade: two logs, and a stake (a fence post) on every other column.
        java.util.function.Predicate<List<BlockPos>> palisade = columns -> columns.stream().allMatch(foot ->
                level.getBlockState(foot).is(Blocks.OAK_LOG) && level.getBlockState(foot.above()).is(Blocks.OAK_LOG)
                        && (Walls.stake(foot.getX(), foot.getZ())
                        ? level.getBlockState(foot.above(2)).is(Blocks.OAK_FENCE) && level.getBlockState(foot.above(3)).isAir()
                        : level.getBlockState(foot.above(2)).isAir()));
        var cobblestone = ResourceId.parse("cobblestone");

        // In the style of its own level, with nothing in stock.
        helper.assertTrue(executeAt(helper, at, "citymustgrow debug village wall") == 1, "debug village wall should raise the wall");
        // Where a tower or a gatehouse stands across the ring, the piece is the wall there; its passage is open.
        var pieces = runtime.physicalWork().wallPieces(village);
        java.util.function.BiPredicate<net.minecraft.world.level.block.Block, Integer> wallStands = (block, height) ->
                feet.stream().filter(foot -> pieces.stream().noneMatch(piece -> piece.covers(foot.getX(), foot.getZ())))
                        .allMatch(foot -> level.getBlockState(foot.above(height - 1)).is(block) && level.getBlockState(foot).is(block)
                                && level.getBlockState(foot.above(height)).isAir());
        helper.assertTrue(wallStands.test(Blocks.COBBLESTONE, Walls.RAMPART), "a walled town's wall is cobblestone, four high");
        for (var gate : pieces.stream().filter(piece -> piece.kind() == com.devscafe.citymustgrow.core.app.WallPiece.Kind.GATEHOUSE)
                .toList()) {
            helper.assertTrue(gate.passage().stream().allMatch(cell -> level.getBlockState(new BlockPos(cell.x(), gate.floor(), cell.z())).isAir()
                            && level.getBlockState(new BlockPos(cell.x(), gate.floor() + 1, cell.z())).isAir()),
                    "the passage of the gatehouse at " + gate.center() + " is open");
        }
        helper.assertTrue(!runtime.physicalWork().wallWalk(village).posts().isEmpty(), "its stairs are built too: archers have posts");
        helper.assertTrue(village.stockpile().amount(cobblestone) == 0, "it costs nothing");

        // As a city: stone bricks, and the cobblestone is not given back.
        helper.assertTrue(executeAt(helper, at, "citymustgrow debug village wall 5") == 1, "debug village wall 5 should rebuild it");
        var cityPieces = runtime.physicalWork().wallPieces(village);
        var notBrick = feet.stream().filter(foot -> cityPieces.stream().noneMatch(piece -> piece.covers(foot.getX(), foot.getZ())))
                .filter(foot -> !(level.getBlockState(foot).is(Blocks.STONE_BRICKS)
                        && level.getBlockState(foot.above(Walls.RAMPART - 1)).is(Blocks.STONE_BRICKS)
                        && level.getBlockState(foot.above(Walls.RAMPART)).isAir()))
                .map(foot -> helper.relativePos(foot) + " " + java.util.stream.IntStream.rangeClosed(0, Walls.RAMPART)
                        .mapToObj(dy -> level.getBlockState(foot.above(dy)).getBlock().getName().getString()).toList())
                .toList();
        helper.assertTrue(notBrick.isEmpty(), "a city's wall is stone bricks, four high; not so at " + notBrick
                + ", pieces " + cityPieces.stream().map(piece -> piece.kind() + "@" + piece.center()).toList()
                + ", before " + pieces.stream().map(piece -> piece.kind() + "@" + piece.center()).toList());
        // Its battlements hang on its outer side: a corbel (a stair upside down, its back to the wall), the
        // parapet level with the walk, and a merlon on every other cell.
        var battlements = runtime.physicalWork().wallBattlements(village);
        helper.assertTrue(battlements.size() >= feet.size(), "a battlement beside each column: " + battlements.size());
        var badBattlements = battlements.stream()
                .filter(piece -> cityPieces.stream().noneMatch(found -> found.covers(piece.cell().x(), piece.cell().z())))
                .filter(piece -> {
                    var corbel = new BlockPos(piece.cell().x(), piece.bottom(), piece.cell().z());
                    if (!level.isLoaded(corbel)) {
                        return false;
                    }
                    var state = level.getBlockState(corbel);
                    boolean hung = piece.corner() ? state.is(Blocks.STONE_BRICKS)
                            : state.is(Blocks.STONE_BRICK_STAIRS)
                            && state.getValue(net.minecraft.world.level.block.StairBlock.HALF)
                            == net.minecraft.world.level.block.state.properties.Half.TOP
                            && state.getValue(net.minecraft.world.level.block.StairBlock.FACING)
                            == net.minecraft.core.Direction.getApproximateNearest(piece.dx(), 0, piece.dz());
                    return !(hung && level.getBlockState(corbel.above()).is(Blocks.STONE_BRICKS)
                            && level.getBlockState(corbel.above(2)).is(Blocks.STONE_BRICKS) == piece.merlon()
                            && (piece.merlon() || level.getBlockState(corbel.above(2)).isAir()));
                })
                .map(piece -> piece.cell() + (piece.merlon() ? " merlon" : "") + (piece.corner() ? " corner" : ""))
                .toList();
        helper.assertTrue(badBattlements.isEmpty(), "the battlements are hung whole: not at " + badBattlements);
        helper.assertTrue(village.level() == VillageLevel.WALLED_TOWN && village.stockpile().amount(cobblestone) == 0,
                "the village keeps its level and gets nothing back");
        helper.assertTrue(runtime.physicalWork().wallReport(village).contains("brick (set by debug"),
                "the wall keeps the style asked for: " + runtime.physicalWork().wallReport(village));

        // As a town: a palisade of logs, two high (a stake on every other), and no stairs.
        helper.assertTrue(executeAt(helper, at, "citymustgrow debug village wall 3") == 1, "debug village wall 3 should rebuild it");
        helper.assertTrue(palisade.test(feet), "a town's wall is a palisade");
        helper.assertTrue(runtime.physicalWork().wallWalk(village).posts().isEmpty(), "a palisade has no walk");
        long blocks = BlockPos.betweenClosedStream(new BlockPos(0, 1, 0), new BlockPos(BIG, BIG_ROOF, BIG)).map(helper::absolutePos)
                .filter(pos -> level.getBlockState(pos).is(net.minecraft.tags.BlockTags.STONE_BRICKS)
                        || level.getBlockState(pos).is(Blocks.STONE_BRICK_STAIRS))
                .count();
        helper.assertTrue(blocks == 0, "nothing of the wall before is left: " + blocks + " blocks");

        // A village has no wall: nothing changes.
        helper.assertTrue(executeAt(helper, at, "citymustgrow debug village wall 2") == 0, "a village of level 2 has no wall");
        helper.assertTrue(palisade.test(feet), "and the wall that stood still stands");

        helper.assertTrue(executeAt(helper, at, "citymustgrow debug village wall remove") == 1, "wall remove should take it down");
        helper.assertTrue(feet.stream().allMatch(foot -> level.getBlockState(foot).isAir()), "the wall is gone");
        helper.assertTrue(!runtime.physicalWork().wallReport(village).contains("set by debug"), "and of its own level again");
        helper.assertTrue(executeAt(helper, at, "citymustgrow debug village wall remove") == 0, "there is nothing more to take down");
        villages(helper).remove(village.id());
        helper.succeed();
    }

    /**
     * A wall of stone with its towers and gatehouses, made a city's and then taken down: each time the pieces
     * that stood come down whole, the ground they stood in is ground again (the wall or the next
     * piece stands on it, at the same height), and nothing of them is left lying about.
     */
    static void aPieceOfTheWallTakenDownLeavesTheGroundWholeAndNothingLyingAbout(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(BIG, BIG_ROOF, BIG))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(BIG, 0, BIG))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        var level = helper.getLevel();
        var center = new BlockPos(24, 1, 24);
        var village = village(helper, center);
        addLot(helper, village, VillageLevel.TOWN_HALL, new BlockPos(23, 0, 23), 3);
        // A square village: its ring has straight stretches long enough for a piece, far enough from the arena's edge.
        for (var corner : List.of(new BlockPos(16, 0, 16), new BlockPos(30, 0, 16), new BlockPos(16, 0, 30), new BlockPos(30, 0, 30))) {
            addLot(helper, village, ResourceId.parse("citymustgrow:house"), corner, 3);
        }
        village.raiseLevel(VillageLevel.WALLED_TOWN);
        villages(helper).save(village);
        var at = helper.absolutePos(center);
        var min = helper.absolutePos(BlockPos.ZERO);
        var max = helper.absolutePos(new BlockPos(BIG, 0, BIG));
        var runtime = com.devscafe.citymustgrow.common.CityMustGrow.running().orElseThrow().runtime().orElseThrow()
                .dimension(level.dimension()).orElseThrow();
        // The foot of every column of the wall (its gateways left out) that is in the arena.
        var feet = Walls.outline(VillageOutline.points(level, village), village.site().center()).stream()
                .filter(column -> column.x() >= Math.min(min.getX(), max.getX()) && column.x() <= Math.max(min.getX(), max.getX())
                        && column.z() >= Math.min(min.getZ(), max.getZ()) && column.z() <= Math.max(min.getZ(), max.getZ()))
                .map(column -> new BlockPos(column.x(), min.getY() + 1, column.z()))
                .toList();
        java.util.function.Function<List<com.devscafe.citymustgrow.core.app.WallPiece>, String> told = all -> all.stream()
                .map(piece -> piece.kind() + " " + piece.recipe().width() + "x" + piece.recipe().depth() + " at "
                        + (piece.center().x() - at.getX()) + "," + (piece.center().z() - at.getZ()) + " floor " + piece.floor())
                .toList().toString();
        var gatehouse = com.devscafe.citymustgrow.core.app.WallPiece.Kind.GATEHOUSE;

        helper.assertTrue(executeAt(helper, at, "citymustgrow debug village wall") == 1, "debug village wall should raise the wall");
        var pieces = runtime.physicalWork().wallPieces(village);
        helper.assertTrue(!pieces.isEmpty(),
                "the wall has towers or gatehouses: " + told.apply(pieces) + ", " + runtime.physicalWork().wallReport(village));
        for (var piece : pieces) {
            helper.assertTrue(piece.floor() == min.getY() + 1, "a piece stands on the ground: " + told.apply(pieces));
            var foot = new BlockPos(piece.center().x(), piece.floor() - 1, piece.center().z());
            helper.assertTrue(!level.getBlockState(foot).isAir() && !level.getBlockState(foot).is(Blocks.GRASS_BLOCK),
                    "its floor is laid in the ground: " + level.getBlockState(foot));
        }

        // A city's wall: every piece of the town's comes down, and the city's stand where they stood, no lower.
        helper.assertTrue(executeAt(helper, at, "citymustgrow debug village wall 5") == 1, "debug village wall 5 should rebuild it");
        var cityPieces = runtime.physicalWork().wallPieces(village);
        helper.assertTrue(!cityPieces.isEmpty() && cityPieces.stream().noneMatch(pieces::contains),
                "the city's wall has pieces of its own: " + told.apply(cityPieces) + ", before " + told.apply(pieces));
        helper.assertTrue(cityPieces.stream().allMatch(piece -> piece.floor() == min.getY() + 1),
                "they stand on the ground the town's stood in, not in a pit: " + told.apply(cityPieces));
        var notBrick = feet.stream().filter(foot -> cityPieces.stream().noneMatch(piece -> piece.covers(foot.getX(), foot.getZ())))
                .filter(foot -> !(level.getBlockState(foot).is(Blocks.STONE_BRICKS)
                        && level.getBlockState(foot.above(Walls.RAMPART - 1)).is(Blocks.STONE_BRICKS)
                        && level.getBlockState(foot.above(Walls.RAMPART)).isAir()))
                .map(foot -> foot.subtract(at).toShortString() + " " + level.getBlockState(foot).getBlock().getName().getString())
                .toList();
        helper.assertTrue(notBrick.isEmpty(), "the rest of the ring is walled in stone bricks, four high; not so at " + notBrick
                + ", pieces " + told.apply(cityPieces) + ", before " + told.apply(pieces));
        for (var gate : cityPieces.stream().filter(piece -> piece.kind() == gatehouse).toList()) {
            helper.assertTrue(gate.passage().stream().allMatch(cell -> level.getBlockState(new BlockPos(cell.x(), gate.floor(), cell.z())).isAir()
                            && level.getBlockState(new BlockPos(cell.x(), gate.floor() + 1, cell.z())).isAir()),
                    "the passage of the gatehouse at " + gate.center() + " is open");
        }

        // Taken down: nothing stands, the ground is whole, and no door nor lantern lies on it.
        helper.assertTrue(executeAt(helper, at, "citymustgrow debug village wall remove") == 1, "wall remove should take it down");
        long standing = BlockPos.betweenClosedStream(new BlockPos(0, 1, 0), new BlockPos(BIG, BIG_ROOF, BIG)).map(helper::absolutePos)
                .filter(pos -> !level.getBlockState(pos).isAir()).count();
        helper.assertTrue(standing == 0, "nothing of the wall nor of its pieces is left standing: " + standing + " blocks");
        var holes = BlockPos.betweenClosedStream(new BlockPos(0, 0, 0), new BlockPos(BIG, 0, BIG)).map(helper::absolutePos)
                .filter(pos -> !level.getBlockState(pos).is(net.minecraft.tags.BlockTags.DIRT)).map(BlockPos::immutable).toList();
        helper.assertTrue(holes.isEmpty(), "the ground the pieces stood in is soil again: " + holes.size() + " are not, the first "
                + holes.stream().findFirst().map(pos -> pos.subtract(at).toShortString() + " " + level.getBlockState(pos)).orElse(""));
        var dropped = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                net.minecraft.world.phys.AABB.encapsulatingFullBlocks(min, max.above(BIG_ROOF + 24)));
        helper.assertTrue(dropped.isEmpty(), "nothing of them lies about: " + dropped.stream()
                .map(item -> item.getItem().getHoverName().getString()).toList());
        villages(helper).remove(village.id());
        helper.succeed();
    }

    /**
     * The cartographer raises a piece of the wall once the wall is laid, paying for it whole; when
     * the village becomes a city its wall is of another stone, and the piece comes down half
     * raised: what was laid and what was paid for and never laid are both back in stock.
     */
    static void aPieceTakenDownHalfRaisedGivesBackAllTheVillagePaidForIt(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(BIG, BIG_ROOF, BIG))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(BIG, 0, BIG))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        var level = helper.getLevel();
        var center = new BlockPos(24, 1, 24);
        var village = village(helper, center);
        addLot(helper, village, VillageLevel.TOWN_HALL, new BlockPos(23, 0, 23), 3);
        for (var corner : List.of(new BlockPos(16, 0, 16), new BlockPos(30, 0, 16), new BlockPos(16, 0, 30), new BlockPos(30, 0, 30))) {
            addLot(helper, village, ResourceId.parse("citymustgrow:house"), corner, 3);
        }
        village.raiseLevel(VillageLevel.WALLED_TOWN);
        var blueprints = new com.devscafe.citymustgrow.common.building.TemplateBlueprints(level.getServer());
        var materials = com.devscafe.citymustgrow.common.content.ContentLoader.load(level.getServer().getResourceManager(), 2,
                problem -> { }).materials();
        var cartography = new LevelCartography(level).withPieces(blueprints, () -> materials)
                .orderedBy((asked, work) -> work == VillageWork.WALL);
        var near = helper.absolutePos(center);
        var min = helper.absolutePos(BlockPos.ZERO);
        var max = helper.absolutePos(new BlockPos(BIG, 0, BIG));
        java.util.function.Predicate<Position> inArena = at -> at.x() >= Math.min(min.getX(), max.getX())
                && at.x() <= Math.max(min.getX(), max.getX()) && at.z() >= Math.min(min.getZ(), max.getZ())
                && at.z() <= Math.max(min.getZ(), max.getZ());
        // In stock: stone for the wall, and what its pieces are made of.
        village.stockpile().deposit(ResourceId.parse("cobblestone"), 4_000);
        var drawn = cartography.piecesOf(village);
        helper.assertTrue(!drawn.isEmpty(), "the wall has towers or gatehouses: " + cartography.wallReport(village));
        for (var piece : drawn) {
            materials.costOf(blueprints.find(piece.recipe().id()).orElseThrow().blueprint().bill()).forEach((material, amount) ->
                    village.stockpile().deposit(material instanceof com.devscafe.citymustgrow.core.economy.MaterialKey.Tag tag
                            ? com.devscafe.citymustgrow.common.building.LevelItemGroups.first(tag.id()).orElseThrow()
                            : material.id(), 2 * amount));
        }
        java.util.function.LongSupplier inStock = () -> village.stockpile().snapshot().values().stream().mapToLong(Long::longValue).sum();

        // The wall first; then the cartographer goes to the foot of a piece. What of the ring is beyond
        // the arena (a neighbouring test's beds may pull it out) is given up, and then no piece is begun.
        Optional<Position> sent = Optional.empty();
        int beyond = 0;
        for (int turn = 0; turn < 6_000 && sent.isEmpty(); turn++) {
            var spot = cartography.next(village, near);
            if (spot.isEmpty()) {
                break;
            }
            if (!inArena.test(spot.get())) {
                cartography.giveUp(village, spot.get());
                beyond++;
            } else if (cartography.piecesOf(village).stream().anyMatch(piece -> piece.foot().equals(spot.get()))) {
                sent = spot;
            } else {
                helper.assertTrue(cartography.build(village, spot.get()), "the cartographer builds where it is sent: " + spot.get());
            }
        }
        helper.assertTrue(sent.isPresent() || beyond > 0,
                "with the wall laid the cartographer goes to a piece: " + cartography.wallReport(village));
        var foot = sent;
        var piece = cartography.piecesOf(village).stream()
                .filter(found -> foot.map(found.foot()::equals).orElse(found.footprint().stream().allMatch(inArena))).findFirst()
                .orElseThrow(() -> helper.assertionException(Component.literal("a piece of the wall stands in the arena: "
                        + cartography.wallReport(village))));
        java.util.function.LongSupplier standing = () -> piece.footprint().stream()
                .flatMap(cell -> java.util.stream.IntStream.rangeClosed(piece.floor(), piece.floor() + 24)
                        .mapToObj(y -> new BlockPos(cell.x(), y, cell.z())))
                .filter(pos -> !level.getBlockState(pos).isAir()).count();
        long before = inStock.getAsLong();
        helper.assertTrue(cartography.build(village, piece.foot()), "the piece is started: " + cartography.wallReport(village)
                + ", stock " + village.stockpile().snapshot());
        long started = inStock.getAsLong();
        // Its floor first, in the ground; then its walls, a few blocks each time the cartographer is at its foot.
        for (int turn = 0; turn < 300 && standing.getAsLong() == 0; turn++) {
            helper.assertTrue(cartography.build(village, piece.foot()), "the piece is raised a little more");
        }
        helper.assertTrue(started < before && inStock.getAsLong() == started && standing.getAsLong() > 0,
                "it is paid for whole, once, and raised a few blocks at a time: paid " + (before - started)
                        + ", standing " + standing.getAsLong());
        helper.assertTrue(cartography.wallReport(village).contains("(0 raised)") && !cartography.wallClosed(village),
                "a wall with a piece half raised is not closed: " + cartography.wallReport(village));

        // A city: the wall is to be of stone bricks, and the town's piece comes down.
        village.raiseLevel(VillageLevel.CITY);
        helper.assertTrue(!cartography.piecesOf(village).contains(piece), "the town's piece is no piece of the city's wall");
        helper.assertTrue(standing.getAsLong() == 0, "what of it stood is taken down: " + standing.getAsLong() + " blocks left");
        helper.assertTrue(piece.footprint().stream().noneMatch(cell ->
                        level.getBlockState(new BlockPos(cell.x(), piece.floor() - 1, cell.z())).isAir()),
                "and the ground it stood in is whole");
        long blocks = blueprints.find(piece.recipe().id()).orElseThrow().blueprint().bill().values().stream()
                .mapToLong(Long::longValue).sum();
        long back = inStock.getAsLong() - started;
        helper.assertTrue(back == blocks, "every block of it is back in stock, laid or not: " + back + " of " + blocks);

        cartography.razeNow(village);
        villages(helper).remove(village.id());
        helper.succeed();
    }

    private static net.minecraft.world.entity.Entity hire(GameTestHelper helper, Village village, BlockPos relative, String persona) {
        helper.assertTrue(executeAt(helper, helper.absolutePos(relative), "citymustgrow debug actor " + persona) == 1,
                "debug actor should spawn a guard");
        var guard = helper.getEntities(com.devscafe.citymustgrow.common.actor.ActorType.get(), relative, 1).getFirst();
        helper.getLevel().getDataStorage().computeIfAbsent(com.devscafe.citymustgrow.common.defense.DefenseSavedData.TYPE)
                .hire(village.id(), guard.getUUID(), helper.getLevel().getGameTime());
        return guard;
    }

    private static void addLot(GameTestHelper helper, Village village, ResourceId building, BlockPos corner, int size) {
        var at = helper.absolutePos(corner);
        village.plan().add(new Lot(building, new Position(at.getX(), at.getY(), at.getZ()), size, size));
    }

    private static Village village(GameTestHelper helper, BlockPos center) {
        var level = helper.getLevel();
        var village = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(center)), Landscape.PLAINS),
                "Muralhas", level.getSeed(), level.getGameTime());
        villages(helper).save(village);
        garrisoned(helper, village);
        return village;
    }

    /**
     * The player's fix for mobs slipping through an unwatched breach: a village short of guards
     * opens fewer of its wall's cardinal gateways ({@link Walls#gatesAllowed}), and
     * {@link LevelCartography#gatesOf} never counts more of them than the village has guards to spare.
     */
    static void aVillageWithFewGuardsOpensFewerGatewaysInItsWall(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, BIG_ROOF, 0), new BlockPos(BIG, BIG_ROOF, BIG))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(BIG, 0, BIG))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        var level = helper.getLevel();
        var center = new BlockPos(24, 1, 24);
        var village = village(helper, center);
        addLot(helper, village, VillageLevel.TOWN_HALL, new BlockPos(23, 0, 23), 3);
        village.raiseLevel(VillageLevel.TOWN);

        var fewGuards = new LevelCartography(level).orderedBy((asked, work) -> work == VillageWork.WALL).guardedBy(v -> 1);
        var manyGuards = new LevelCartography(level).orderedBy((asked, work) -> work == VillageWork.WALL).guardedBy(v -> 4);

        var fewGates = fewGuards.gatesOf(village);
        var manyGates = manyGuards.gatesOf(village);

        helper.assertTrue(!fewGates.isEmpty(), "even one guard's village has a way in: " + fewGates);
        helper.assertTrue(fewGates.size() < manyGates.size(),
                "fewer guards leave fewer gateways open: " + fewGates.size() + " vs " + manyGates.size());
        helper.assertTrue(manyGates.size() <= Walls.MAX_AXIS_GATES, "never more than the four cardinal gateways: " + manyGates);
        villages(helper).remove(village.id());
        helper.succeed();
    }
}
