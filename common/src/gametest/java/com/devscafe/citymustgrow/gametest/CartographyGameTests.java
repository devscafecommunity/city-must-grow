package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.executeAt;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.garrisoned;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.defense.VillageOutline;
import com.devscafe.citymustgrow.common.work.LevelCartography;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.defense.Walls;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import com.devscafe.citymustgrow.core.village.WallExpansions;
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
        var cartography = new LevelCartography(helper.getLevel());
        var near = helper.absolutePos(center);

        helper.assertTrue(cartography.next(village, near).isEmpty(), "no wall before the town hall");
        addLot(helper, village, VillageLevel.TOWN_HALL, new BlockPos(11, 0, 11), 3);
        village.raiseLevel(VillageLevel.VILLAGE);
        village.stockpile().deposit(OAK, 2);
        helper.assertTrue(cartography.next(village, near).isEmpty(), "no wall before the village is a town");
        helper.assertTrue(!cartography.wallClosed(village), "nor is a wall never begun closed");
        village.raiseLevel(VillageLevel.TOWN);
        village.stockpile().withdrawUpTo(OAK, 2);
        helper.assertTrue(cartography.next(village, near).isEmpty(), "no wall without logs to build it");
        village.stockpile().deposit(OAK, 2);

        // A way crossing the ring stays open.
        var ring = Walls.outline(VillageOutline.points(helper.getLevel(), village), village.site().center());
        var crossing = ring.getFirst();
        var crossingGround = new BlockPos(crossing.x(), helper.absolutePos(BlockPos.ZERO).getY(), crossing.z());
        helper.getLevel().setBlockAndUpdate(crossingGround, Blocks.DIRT_PATH.defaultBlockState());
        helper.assertTrue(!cartography.build(village, new Position(crossing.x(), crossingGround.getY() + 1, crossing.z())),
                "a way through the ring is never walled");

        var first = cartography.next(village, near).orElseThrow(
                () -> helper.assertionException(Component.literal("a young village with logs walls itself")));
        helper.assertTrue(ring.contains(new Position(first.x(), 0, first.z())), "the wall runs on the ring: " + first);
        helper.assertTrue(cartography.build(village, first), "the cartographer lays the column");
        var placed = new BlockPos(first.x(), first.y(), first.z());
        helper.assertTrue(helper.getLevel().getBlockState(placed).is(Blocks.OAK_FENCE), "a young village's wall is a palisade");
        helper.assertTrue(village.stockpile().amount(OAK) == 1, "each column is paid from the stock");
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
            boolean standing = helper.getLevel().getBlockState(new BlockPos(column.x(), column.y(), column.z())).is(Blocks.OAK_FENCE);
            helper.assertTrue(stays == standing, "a column stays only while the wall runs there: " + column);
            refunded += stays ? 0 : 1;
        }
        helper.assertTrue(village.stockpile().amount(OAK) == refunded, "the logs of the columns taken down are back in stock");
        villages(helper).remove(village.id());
        helper.succeed();
    }

    /**
     * RP.6: a town (cobblestone tier) rebuilds the palisade it raised as a village in stone, its
     * logs back in stock; and a column below its neighbour up a step stands as high as it.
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
        village.raiseLevel(VillageLevel.WALLED_TOWN);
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
        // An old palisade where the ring runs, and the ground a block higher under the next column.
        level.setBlockAndUpdate(top(level, other), Blocks.OAK_FENCE.defaultBlockState());
        level.setBlockAndUpdate(top(level, high), Blocks.GRASS_BLOCK.defaultBlockState());
        village.stockpile().deposit(ResourceId.parse("cobblestone"), 20);
        var cartography = new LevelCartography(level);

        var otherSpot = top(level, other).below();
        helper.assertTrue(cartography.build(village, new Position(otherSpot.getX(), otherSpot.getY(), otherSpot.getZ())),
                "the palisade is rebuilt in stone");
        helper.assertTrue(level.getBlockState(otherSpot).is(Blocks.COBBLESTONE_WALL), "a town's wall is cobblestone");
        helper.assertTrue(village.stockpile().amount(OAK) == 1, "the palisade's log is back in stock");

        helper.assertTrue(cartography.build(village, new Position(lowSpot.getX(), lowSpot.getY(), lowSpot.getZ())),
                "the column below the step is built");
        helper.assertTrue(level.getBlockState(lowSpot).is(Blocks.COBBLESTONE_WALL)
                        && level.getBlockState(lowSpot.above()).is(Blocks.COBBLESTONE_WALL),
                "the column below the step stands two high");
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

    private static void clearRoofAndGrass(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(23, ROOF, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(23, 0, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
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
}
