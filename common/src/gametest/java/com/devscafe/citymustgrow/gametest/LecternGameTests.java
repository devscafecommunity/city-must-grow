package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.garrisoned;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.building.ChestHome;
import com.devscafe.citymustgrow.common.building.TemplateBlueprints;
import com.devscafe.citymustgrow.common.building.TownHall;
import com.devscafe.citymustgrow.common.building.WorksSavedData;
import com.devscafe.citymustgrow.common.building.VillageSquare;
import com.devscafe.citymustgrow.common.info.VillageInfo;
import com.devscafe.citymustgrow.common.storehouse.VillageChestBlocks;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.app.GeneratedPlaces;
import com.devscafe.citymustgrow.core.building.Orientation;
import com.devscafe.citymustgrow.core.building.Placement;
import com.devscafe.citymustgrow.core.structure.Anchor;
import com.devscafe.citymustgrow.core.structure.Palettes;
import com.devscafe.citymustgrow.core.structure.StorehouseGenerator;
import com.devscafe.citymustgrow.core.structure.StructureRecipe;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Storage;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.devscafe.citymustgrow.protocol.VillageBook;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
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
        var board = BlockPos.betweenClosedStream(center.offset(-6, -1, -6), center.offset(6, 1, 6))
                .filter(pos -> level.getBlockState(pos).is(com.devscafe.citymustgrow.common.info.VillageBoardBlocks.block()))
                .map(BlockPos::immutable).findFirst();
        int again = VillageSquare.furnish(level, village);
        // The table goes missing: the village sets it again, and only it.
        table.ifPresent(pos -> level.removeBlock(pos, false));
        int mended = VillageSquare.furnish(level, village);
        // A village with its hall is left alone: the hall brings its own.
        lectern.ifPresent(pos -> level.removeBlock(pos, false));
        village.plan().add(new Lot(TownHall.ID, new Position(10_000, 1, 10_000), 7, 7));
        int withHall = VillageSquare.furnish(level, village);

        villages(helper).remove(village.id());
        helper.assertTrue(first == 3 && lectern.isPresent() && table.isPresent() && board.isPresent(),
                "a lectern, a cartography table and the board should be set, placed " + first);
        helper.assertTrue(lectern.get().distManhattan(board.get()) == 1, "the board beside the lectern: " + board.get());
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

    /**
     * A storehouse the generator drew is stacked with goods to its walls, so it has no free corner:
     * the chest takes the place of one of its barrels, the one nearest its door with no lantern on
     * it, found from the plan (docs/decisions/integracao-dos-geradores.md, step 1). Where its only
     * barrel carries a lantern, the chest stands on the floor by the door, never on the hay.
     */
    static void theVillageChestTakesABarrelInAGeneratedStorehouse(GameTestHelper helper) {
        ground(helper);
        var level = helper.getLevel();
        // Seed 7 keeps barrels along a wall; seed 5 only the one under its lantern.
        var barrelled = storehouseWithChest(helper, "Celeiro Teste", 7L, new BlockPos(1, 0, 8), new BlockPos(18, 1, 2));
        var lanterned = storehouseWithChest(helper, "Palheiro Teste", 5L, new BlockPos(12, 0, 8), new BlockPos(20, 1, 2));

        var moved = ChestHome.settle(level, barrelled.village());
        var again = ChestHome.settle(level, barrelled.village());
        var fallback = ChestHome.settle(level, lanterned.village());
        var now = barrelled.chest();
        var floored = lanterned.chest();

        villages(helper).remove(barrelled.village().id());
        villages(helper).remove(lanterned.village().id());
        helper.assertTrue(barrelled.barrels().size() > 1, "the plan marks the storehouse's barrels: " + barrelled.barrels());
        helper.assertTrue(moved.isPresent() && moved.get().equals(now), "the chest should move, got " + moved);
        helper.assertTrue(barrelled.barrels().contains(now),
                "into one of the barrels' places, not " + now + " (barrels " + barrelled.barrels() + ")");
        helper.assertTrue(level.getBlockState(now).is(VillageChestBlocks.block()), "the chest stands there");
        helper.assertTrue(!level.getBlockState(now.above()).is(Blocks.LANTERN), "with no lantern on it");
        helper.assertTrue(level.getBlockState(barrelled.from()).isAir(), "the old chest is gone");
        helper.assertTrue(again.isEmpty(), "a chest at home does not move again");
        helper.assertTrue(fallback.isPresent() && fallback.get().equals(floored), "the other chest moves too, got " + fallback);
        helper.assertTrue(floored.getY() == lanterned.door().getY(),
                "on the floor its door opens on, at " + floored + ", door at " + lanterned.door());
        helper.assertTrue(!level.getBlockState(floored.below()).is(Blocks.HAY_BLOCK), "not on the hay: " + floored);
        helper.succeed();
    }

    private record Stocked(Village village, BlockPos from, List<BlockPos> barrels, BlockPos door) {

        BlockPos chest() {
            var at = village.storehouse().orElseThrow().chest();
            return new BlockPos(at.x(), at.y(), at.z());
        }
    }

    /** A village with its chest at {@code chest} and a generated storehouse of 9 by 13 at {@code corner}, finished. */
    private static Stocked storehouseWithChest(GameTestHelper helper, String name, long seed, BlockPos corner, BlockPos chest) {
        var level = helper.getLevel();
        var village = found(helper, name);
        helper.setBlock(chest, VillageChestBlocks.block());
        village.establishStorehouse(SettlementScanner.position(helper.absolutePos(chest)));
        var recipe = new StructureRecipe(StorehouseGenerator.TYPE, StorehouseGenerator.VERSION, 9, 13, 1, 0,
                Palettes.DEFAULT, seed);
        var loaded = new TemplateBlueprints(level.getServer()).find(recipe.id()).orElseThrow(() -> helper.assertionException(
                net.minecraft.network.chat.Component.literal("no " + recipe.id())));
        var blueprint = loaded.blueprint();
        var at = helper.absolutePos(corner);
        var storehouse = new Lot(Storage.STOREHOUSE, new Position(at.getX(), at.getY(), at.getZ()),
                blueprint.width(), blueprint.depth());
        // Raised at once, as the builder leaves it, and remembered as the village's work.
        for (var placement : blueprint.placements()) {
            var cell = Orientation.place(storehouse, blueprint, 0, placement);
            var pos = new BlockPos(cell.x(), cell.y(), cell.z());
            if (placement.kind() == Placement.Kind.AIR) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            } else if (placement.kind().builds()) {
                level.setBlock(pos, loaded.palette().get(placement.state()), Block.UPDATE_CLIENTS);
            }
        }
        village.plan().add(storehouse);
        level.getDataStorage().computeIfAbsent(WorksSavedData.TYPE).finished(village.id(), storehouse, recipe.id(), 0);
        var places = GeneratedPlaces.of(storehouse, recipe.id(), 0);
        var barrels = places.stream().filter(place -> place.kind() == Anchor.Kind.STORAGE)
                .map(place -> new BlockPos(place.at().x(), place.at().y(), place.at().z()))
                .toList();
        var door = places.stream().filter(place -> place.kind() == Anchor.Kind.ENTRANCE)
                .map(place -> new BlockPos(place.at().x(), place.at().y(), place.at().z()))
                .findFirst().orElseThrow();
        return new Stocked(village, helper.absolutePos(chest), barrels, door);
    }

    /**
     * A lectern is vanilla's (and the librarian's): using it opens no book, whatever is in hand. The
     * book a village is read by, at its board, says what the village asks; the summary key says it in a line.
     */
    static void theLecternIsVanillasAndTheBookSaysWhatAVillageAsks(GameTestHelper helper) {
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
        var summary = VillageInfo.summary(book).getString();
        villages(helper).remove(village.id());
        level.setBlockAndUpdate(lectern, Blocks.LECTERN.defaultBlockState());
        var noVillage = mod.onBlockUse(player, InteractionHand.MAIN_HAND, lectern);
        level.getServer().getPlayerList().remove(player);

        helper.assertTrue(emptyHand == InteractionResult.PASS && withABlock == InteractionResult.PASS && withABook == InteractionResult.PASS,
                "a lectern opens no village book, got " + emptyHand + " " + withABlock + " " + withABook);
        helper.assertTrue(summary.contains("Atril Teste"), "the summary names the village: " + summary);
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
        var tree = book.tree();
        boolean lowestFirst = java.util.stream.IntStream.range(1, tree.size())
                .allMatch(at -> tree.get(at - 1).level() <= tree.get(at).level());
        // Every building, each grade of a workshop its own branch, grown from the grade before.
        // Forty, the tavern (decision tavernas-e-mercenarios) and the stables' three grades (decision comercios).
        helper.assertTrue(tree.size() == 44 && tree.stream().anyMatch(branch -> branch.building().equals("citymustgrow:forge_2")
                        && branch.from().equals("citymustgrow:forge")) && tree.getFirst().building().equals("citymustgrow:town_hall") && lowestFirst
                && tree.getLast().level() == 6
                && tree.stream().anyMatch(branch -> branch.building().equals("citymustgrow:two_storey_house")
                        && branch.from().equals("citymustgrow:improved_house"))
                && tree.stream().anyMatch(branch -> branch.building().equals("citymustgrow:manor")
                        && branch.from().equals("citymustgrow:town_hall")), "the whole tree, lowest level first: " + tree);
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
