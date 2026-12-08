package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.garrisoned;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.building.ChestHome;
import com.devscafe.citymustgrow.common.building.TownHall;
import com.devscafe.citymustgrow.common.building.VillageSquare;
import com.devscafe.citymustgrow.common.info.VillageInfo;
import com.devscafe.citymustgrow.common.storehouse.VillageChestBlocks;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Storage;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.devscafe.citymustgrow.protocol.VillageBook;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LecternBlock;

/**
 * Village progression, step 3: the village is read at its lectern, which a hamlet has in its
 * square from the first day (with the cartography table beside it); and the village chest lives in
 * the storehouse once there is one.
 */
final class LecternGameTests {

    private static final BlockPos CENTER = new BlockPos(6, 1, 6);
    private static final int ROOF = 12;

    private LecternGameTests() {
    }

    static void aHamletHasALecternAndACartographyTableInItsSquare(GameTestHelper helper) {
        ground(helper);
        var level = helper.getLevel();
        var village = found(helper, "Praca Teste");
        var center = helper.absolutePos(CENTER);

        int first = VillageSquare.furnish(level, village);
        var lectern = BlockPos.betweenClosedStream(center.offset(-5, -1, -5), center.offset(5, 1, 5))
                .filter(pos -> level.getBlockState(pos).is(Blocks.LECTERN)).map(BlockPos::immutable).findFirst();
        var table = BlockPos.betweenClosedStream(center.offset(-6, -1, -6), center.offset(6, 1, 6))
                .filter(pos -> level.getBlockState(pos).is(Blocks.CARTOGRAPHY_TABLE)).map(BlockPos::immutable).findFirst();
        int again = VillageSquare.furnish(level, village);
        // The table goes missing: the village sets it again, and only it.
        table.ifPresent(pos -> level.removeBlock(pos, false));
        int mended = VillageSquare.furnish(level, village);
        // A village with its hall is left alone: the hall brings its own.
        lectern.ifPresent(pos -> level.removeBlock(pos, false));
        village.plan().add(new Lot(TownHall.ID, new Position(10_000, 1, 10_000), 7, 7));
        int withHall = VillageSquare.furnish(level, village);

        villages(helper).remove(village.id());
        helper.assertTrue(first == 2 && lectern.isPresent() && table.isPresent(),
                "a lectern and a cartography table should be set, placed " + first);
        helper.assertTrue(lectern.get().distManhattan(table.get()) == 1, "side by side: " + lectern.get() + " " + table.get());
        helper.assertTrue(lectern.get().distSqr(center) >= 4, "off the bell: " + lectern.get());
        helper.assertTrue(again == 0, "nothing more is set while both stand, placed " + again);
        helper.assertTrue(mended == 1 && level.getBlockState(table.get()).is(Blocks.CARTOGRAPHY_TABLE),
                "the missing table is set again, placed " + mended);
        helper.assertTrue(withHall == 0, "a village with its hall furnishes no square, placed " + withHall);
        helper.succeed();
    }

    static void theVillageChestMovesIntoTheFirstStorehouse(GameTestHelper helper) {
        ground(helper);
        var level = helper.getLevel();
        room(helper, 12, 18);
        var village = found(helper, "Arca Teste");
        var chestAt = helper.absolutePos(new BlockPos(8, 1, 6));
        helper.setBlock(new BlockPos(8, 1, 6), VillageChestBlocks.block());
        village.establishStorehouse(SettlementScanner.position(chestAt));
        var corner = helper.absolutePos(new BlockPos(12, 0, 12));
        var storehouse = new Lot(Storage.STOREHOUSE, new Position(corner.getX(), corner.getY(), corner.getZ()), 7, 7);

        var before = ChestHome.settle(level, village);
        village.plan().add(storehouse);
        var moved = ChestHome.settle(level, village);
        var again = ChestHome.settle(level, village);
        var chest = village.storehouse().orElseThrow().chest();
        var now = new BlockPos(chest.x(), chest.y(), chest.z());
        // A hall finished later does not take the chest from the storehouse.
        var hall = new Lot(TownHall.ID, new Position(corner.getX() - 12, corner.getY(), corner.getZ()), 5, 5);
        village.plan().add(hall);
        var followed = TownHall.moveChestBeside(level, village, hall, helper.absolutePos(new BlockPos(2, 1, 14)));

        villages(helper).remove(village.id());
        helper.assertTrue(before.isEmpty(), "with no storehouse the chest stays by the bell");
        helper.assertTrue(moved.isPresent() && moved.get().equals(now), "the chest should move, got " + moved);
        helper.assertTrue(now.getX() > corner.getX() && now.getX() < corner.getX() + 6 && now.getZ() > corner.getZ()
                && now.getZ() < corner.getZ() + 6, "inside the storehouse's walls: " + now);
        helper.assertTrue(level.getBlockState(chestAt).isAir(), "the old chest is gone");
        helper.assertTrue(level.getBlockState(now).is(VillageChestBlocks.block()), "and stands in the storehouse");
        helper.assertTrue(again.isEmpty(), "a chest at home does not move again");
        helper.assertTrue(followed.isEmpty(), "the hall does not take the chest from the storehouse");
        helper.succeed();
    }

    static void usingAnEmptyLecternOpensTheVillageBook(GameTestHelper helper) {
        ground(helper);
        var level = helper.getLevel();
        var village = found(helper, "Atril Teste");
        village.growPopulation(4);
        helper.setBlock(CENTER.east(3), Blocks.LECTERN);
        var lectern = helper.absolutePos(CENTER.east(3));
        var mod = CityMustGrow.running().orElseThrow();
        var dimension = mod.runtime().orElseThrow().dimension(level.dimension()).orElseThrow();
        var player = GameTestSupport.connectPlayer(helper, "leitor");
        player.snapTo(lectern.getX() + 0.5, lectern.getY(), lectern.getZ() + 1.5);

        var emptyHand = mod.onBlockUse(player, InteractionHand.MAIN_HAND, lectern);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WRITABLE_BOOK));
        var withABook = mod.onBlockUse(player, InteractionHand.MAIN_HAND, lectern);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COBBLESTONE));
        var withABlock = mod.onBlockUse(player, InteractionHand.MAIN_HAND, lectern);
        var offHand = mod.onBlockUse(player, InteractionHand.OFF_HAND, lectern);
        level.setBlockAndUpdate(lectern, level.getBlockState(lectern).setValue(LecternBlock.HAS_BOOK, true));
        var holdingABook = mod.onBlockUse(player, InteractionHand.MAIN_HAND, lectern);
        var book = VillageInfo.book(dimension, village, level.getGameTime());
        villages(helper).remove(village.id());
        level.setBlockAndUpdate(lectern, Blocks.LECTERN.defaultBlockState());
        var noVillage = mod.onBlockUse(player, InteractionHand.MAIN_HAND, lectern);
        level.getServer().getPlayerList().remove(player);

        helper.assertTrue(emptyHand == InteractionResult.SUCCESS, "an empty lectern opens the book, got " + emptyHand);
        helper.assertTrue(withABlock == InteractionResult.SUCCESS, "whatever is in hand, got " + withABlock);
        helper.assertTrue(withABook == InteractionResult.PASS, "a book in hand is for the lectern, got " + withABook);
        helper.assertTrue(offHand == InteractionResult.PASS, "the off hand opens nothing, got " + offHand);
        helper.assertTrue(holdingABook == InteractionResult.PASS, "a lectern with a book is vanilla's, got " + holdingABook);
        helper.assertTrue(noVillage == InteractionResult.PASS, "a lectern in no village is vanilla's, got " + noVillage);
        helper.assertTrue(book.level() == 1 && book.topLevel() == 6 && book.canRise(), "a hamlet: " + book.level());
        helper.assertTrue(book.goals().equals(java.util.List.of(new VillageBook.Goal("built.citymustgrow:town_hall >= 1",
                "built.citymustgrow:town_hall", 0, 1, false))), "it says what a village asks: " + book.goals());
        helper.assertTrue(!book.pressures().isEmpty() && book.pressures().getFirst().need().equals("citymustgrow:town_hall")
                && book.pressures().getFirst().answer().equals("citymustgrow:town_hall"),
                "the hall presses first: " + book.pressures());
        helper.assertTrue(book.pressures().stream().anyMatch(pressure -> !pressure.answered()),
                "what its level cannot answer yet is shown too: " + book.pressures());
        helper.assertTrue(book.tree().size() == 10 && book.tree().getFirst().building().equals("citymustgrow:town_hall")
                && book.tree().getLast().level() == 5
                && book.tree().getLast().from().equals("citymustgrow:improved_house"), "the whole tree, lowest level first: " + book.tree());
        helper.succeed();
    }

    private static Village found(GameTestHelper helper, String name) {
        var level = helper.getLevel();
        var village = Village.found(new VillageId(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8))),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(CENTER)), Landscape.PLAINS), name,
                level.getSeed(), level.getGameTime());
        villages(helper).save(village);
        garrisoned(helper, village);
        return village;
    }

    /** A walled room of seven by seven from {@code from} to {@code to} on both axes, its door on the west wall. */
    private static void room(GameTestHelper helper, int from, int to) {
        for (int y = 1; y <= 3; y++) {
            for (int i = from; i <= to; i++) {
                helper.setBlock(new BlockPos(i, y, from), Blocks.COBBLESTONE);
                helper.setBlock(new BlockPos(i, y, to), Blocks.COBBLESTONE);
                helper.setBlock(new BlockPos(from, y, i), Blocks.COBBLESTONE);
                helper.setBlock(new BlockPos(to, y, i), Blocks.COBBLESTONE);
            }
        }
        helper.setBlock(new BlockPos(from, 1, from + 3), Blocks.AIR);
        helper.setBlock(new BlockPos(from, 2, from + 3), Blocks.AIR);
    }

    private static void ground(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(23, ROOF, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(23, 0, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
    }
}
