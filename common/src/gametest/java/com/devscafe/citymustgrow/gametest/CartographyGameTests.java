package com.devscafe.citymustgrow.gametest;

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
import com.devscafe.citymustgrow.core.village.VillageTier;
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

    private CartographyGameTests() {
    }

    static void theCartographerWallsTheVillageAndLeavesItsWaysOpen(GameTestHelper helper) {
        clearRoofAndGrass(helper);
        var center = new BlockPos(12, 1, 12);
        var village = village(helper, center);
        var cartography = new LevelCartography(helper.getLevel());
        var near = helper.absolutePos(center);

        helper.assertTrue(cartography.next(village, near).isEmpty(), "no wall before the town hall");
        addLot(helper, village, VillageTier.TOWN_HALL, new BlockPos(11, 0, 11), 3);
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

    static void theCartographerBridgesWaterAFootpathCannotWalkRound(GameTestHelper helper) {
        clearRoofAndGrass(helper);
        // A channel across the whole area, three wide: the house to the south, the plaza to the north.
        BlockPos.betweenClosed(new BlockPos(0, 0, 9), new BlockPos(23, 0, 11))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.WATER));
        var village = village(helper, new BlockPos(12, 1, 3));
        addLot(helper, village, ResourceId.parse("house"), new BlockPos(10, 0, 16), 3);
        addLot(helper, village, VillageTier.TOWN_HALL, new BlockPos(1, 0, 1), 3);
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
