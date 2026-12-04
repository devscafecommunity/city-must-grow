package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

/**
 * The village warehouse: a real chest, built from the village's own logs, that mirrors its stock.
 * What players take leaves the stock, what they put in joins it, their own (customised) items are
 * never touched, and a broken chest takes what it showed with it.
 */
final class StorehouseGameTests {

    private static final BlockPos CENTER = new BlockPos(8, 1, 5);
    private static final ResourceId BREAD = ResourceId.parse("bread");
    private static final ResourceId OAK_LOG = ResourceId.parse("oak_log");
    private static final ResourceId COBBLESTONE = ResourceId.parse("cobblestone");
    private static final ResourceId DIAMOND_SWORD = ResourceId.parse("diamond_sword");

    private StorehouseGameTests() {
    }

    static void storehouseMirrorsTheStock(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(15, 0, 9))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.SMOOTH_STONE)); // not quarryable rock
        var village = foundVillage(helper);
        village.stockpile().deposit(OAK_LOG, 5);
        village.stockpile().deposit(BREAD, 10);

        helper.startSequence()
                .thenWaitUntil(() -> {
                    helper.assertTrue(village.storehouse().isPresent(), "village should have built its chest");
                    helper.assertTrue(count(chest(helper, village), Items.BREAD) == 10 && count(chest(helper, village), Items.OAK_LOG) == 3,
                            "chest should show 10 bread and the 3 logs left after building it");
                })
                .thenExecute(() -> {
                    var chest = chest(helper, village);
                    chest.removeItem(slotOf(chest, Items.BREAD), 4);           // a player takes 4 bread
                    chest.setItem(firstEmpty(chest), new ItemStack(Items.COBBLESTONE, 5)); // and gives 5 stone
                    var sword = new ItemStack(Items.DIAMOND_SWORD);
                    sword.set(DataComponents.CUSTOM_NAME, Component.literal("Excalibur"));
                    chest.setItem(firstEmpty(chest), sword);                   // and stores their own sword
                })
                .thenWaitUntil(() -> {
                    helper.assertTrue(village.stockpile().amount(BREAD) == 6, "taken bread should leave the stock");
                    helper.assertTrue(village.stockpile().amount(COBBLESTONE) == 5, "given stone should join the stock");
                    helper.assertTrue(village.stockpile().amount(DIAMOND_SWORD) == 0, "a player's own item is not the village's");
                    helper.assertTrue(count(chest(helper, village), Items.DIAMOND_SWORD) == 1, "a player's own item stays in the chest");
                })
                .thenExecute(() -> helper.getLevel().destroyBlock(chestPos(village), true))
                .thenWaitUntil(() -> {
                    helper.assertTrue(village.storehouse().isEmpty(), "a broken chest is no longer the warehouse");
                    helper.assertTrue(village.stockpile().amount(BREAD) == 0 && village.stockpile().amount(OAK_LOG) == 0,
                            "what the broken chest showed left the village, stock is " + village.stockpile().snapshot());
                })
                .thenExecute(() -> villages(helper).remove(village.id()))
                .thenSucceed();
    }

    private static Village foundVillage(GameTestHelper helper) {
        var level = helper.getLevel();
        var center = SettlementScanner.position(helper.absolutePos(CENTER));
        var village = Village.found(new VillageId(UUID.randomUUID()), VillageSite.at(center, Landscape.PLAINS),
                "Armazem Teste", level.getSeed(), level.getGameTime());
        villages(helper).save(village);
        return village;
    }

    private static BlockPos chestPos(Village village) {
        Position chest = village.storehouse().orElseThrow().chest();
        return new BlockPos(chest.x(), chest.y(), chest.z());
    }

    /** By absolute position: {@code GameTestHelper#relativePos} mirrors positions for unrotated tests. */
    private static ChestBlockEntity chest(GameTestHelper helper, Village village) {
        if (helper.getLevel().getBlockEntity(chestPos(village)) instanceof ChestBlockEntity chest) {
            return chest;
        }
        throw helper.assertionException(Component.literal("no chest at the warehouse position"));
    }

    private static int count(ChestBlockEntity chest, Item item) {
        return IntStream.range(0, chest.getContainerSize())
                .mapToObj(chest::getItem)
                .filter(stack -> stack.is(item))
                .mapToInt(ItemStack::getCount)
                .sum();
    }

    private static int slotOf(ChestBlockEntity chest, Item item) {
        return IntStream.range(0, chest.getContainerSize()).filter(slot -> chest.getItem(slot).is(item)).findFirst().orElseThrow();
    }

    private static int firstEmpty(ChestBlockEntity chest) {
        return IntStream.range(0, chest.getContainerSize()).filter(slot -> chest.getItem(slot).isEmpty()).findFirst().orElseThrow();
    }
}
