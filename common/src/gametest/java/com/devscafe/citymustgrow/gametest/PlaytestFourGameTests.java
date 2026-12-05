package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.garrisoned;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.building.TownHall;
import com.devscafe.citymustgrow.common.work.LevelForest;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

/**
 * Fourth playtest: a tree grown against a house is cut without the house's beams, and the
 * warehouse chest follows the bell into the town hall, contents and all.
 */
final class PlaytestFourGameTests {

    private static final int ROOF = 12;

    private PlaytestFourGameTests() {
    }

    static void aTreeAgainstAHouseIsCutWithoutTheHouse(GameTestHelper helper) {
        clear(helper);
        // A tree: a trunk on dirt with natural leaves on top.
        for (int y = 1; y <= 4; y++) {
            helper.setBlock(new BlockPos(6, y, 6), Blocks.OAK_LOG);
        }
        helper.setBlock(new BlockPos(6, 5, 6), Blocks.OAK_LEAVES);
        helper.setBlock(new BlockPos(5, 4, 6), Blocks.OAK_LEAVES);
        // A house's beam right against the trunk, on its planks wall.
        helper.setBlock(new BlockPos(7, 3, 6), Blocks.OAK_LOG);
        helper.setBlock(new BlockPos(8, 3, 6), Blocks.OAK_PLANKS);
        helper.setBlock(new BlockPos(7, 3, 7), Blocks.OAK_PLANKS);

        var forest = new LevelForest(helper.getLevel());
        var tree = forest.treesNear(SettlementScanner.position(helper.absolutePos(new BlockPos(6, 1, 6))), 4)
                .findFirst().orElseThrow(() -> helper.assertionException(Component.literal("the tree should be found")));
        var beam = SettlementScanner.position(helper.absolutePos(new BlockPos(7, 3, 6)));
        helper.assertTrue(!tree.logs().contains(beam), "the house's beam is not part of the tree");
        helper.assertTrue(tree.logs().size() == 4, "the whole trunk is: " + tree.logs().size());
        helper.succeed();
    }

    static void theWarehouseChestFollowsTheBellIntoTheHall(GameTestHelper helper) {
        clear(helper);
        var level = helper.getLevel();
        var bell = helper.absolutePos(new BlockPos(4, 1, 4));
        helper.setBlock(new BlockPos(4, 1, 4), Blocks.BELL);
        var village = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(SettlementScanner.position(bell), Landscape.PLAINS), "Arcas", level.getSeed(), level.getGameTime());
        villages(helper).save(village);
        garrisoned(helper, village);
        var chestAt = helper.absolutePos(new BlockPos(6, 1, 4));
        helper.setBlock(new BlockPos(6, 1, 4), Blocks.CHEST);
        ((ChestBlockEntity) level.getBlockEntity(chestAt)).setItem(3, new ItemStack(Items.BREAD, 12));
        village.establishStorehouse(SettlementScanner.position(chestAt));
        var corner = helper.absolutePos(new BlockPos(12, 0, 12));
        var hall = new Lot(TownHall.ID, new Position(corner.getX(), corner.getY(), corner.getZ()), 7, 7);
        village.plan().add(hall);

        var newBell = TownHall.moveBellInto(level, village, hall).orElseThrow(
                () -> helper.assertionException(Component.literal("the bell should move in")));
        var chest = village.storehouse().orElseThrow().chest();
        var newChest = new BlockPos(chest.x(), chest.y(), chest.z());
        helper.assertTrue(!newChest.equals(chestAt), "the chest moved");
        helper.assertTrue(newChest.distSqr(newBell) <= 4, "the chest stands beside the bell: " + newChest);
        helper.assertTrue(level.getBlockState(chestAt).isAir(), "the old chest is gone");
        helper.assertTrue(level.getBlockEntity(newChest) instanceof ChestBlockEntity moved
                && moved.getItem(3).is(Items.BREAD) && moved.getItem(3).getCount() == 12, "with what it held");
        villages(helper).remove(village.id());
        helper.succeed();
    }

    private static void clear(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(23, ROOF, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(23, 0, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
    }
}
