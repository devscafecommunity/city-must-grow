package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.connectPlayer;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.item.CreativeTabs;
import com.devscafe.citymustgrow.common.item.Wearables;
import com.devscafe.citymustgrow.common.reading.Books;
import com.devscafe.citymustgrow.common.reading.SkillBookItem;
import java.util.TreeSet;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;

/**
 * The Veste de Peregrino (decision itens-do-mod): the whole item-asset pipeline's demo set equips
 * into the right slots and carries the {@code DataComponents.EQUIPPABLE} component the new (1.21.2+)
 * equipment-asset system reads to find the model's texture.
 */
final class ItemGameTests {

    private ItemGameTests() {
    }

    static void thePilgrimsGarbEquipsIntoItsSlots(GameTestHelper helper) {
        var player = connectPlayer(helper, "Peregrino");
        try {
            player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Wearables.hood()));
            player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Wearables.cloak()));
            player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Wearables.leggings()));
            player.setItemSlot(EquipmentSlot.FEET, new ItemStack(Wearables.boots()));
            helper.assertTrue(player.getItemBySlot(EquipmentSlot.HEAD).is(Wearables.hood()), "the hood should sit on the head");
            helper.assertTrue(player.getItemBySlot(EquipmentSlot.CHEST).is(Wearables.cloak()), "the cloak should sit on the chest");
            helper.assertTrue(player.getItemBySlot(EquipmentSlot.LEGS).is(Wearables.leggings()), "the leggings should sit on the legs");
            helper.assertTrue(player.getItemBySlot(EquipmentSlot.FEET).is(Wearables.boots()), "the boots should sit on the feet");
            assertEquippable(helper, Wearables.cloak(), EquipmentSlot.CHEST);
            assertEquippable(helper, Wearables.leggings(), EquipmentSlot.LEGS);
        } finally {
            helper.getLevel().getServer().getPlayerList().remove(player);
        }
        helper.succeed();
    }

    /**
     * All that is the mod's is on the mod's own pages of the creative inventory and on none of
     * vanilla's: every registered item of ours is shown by one of our tabs, no tab of another
     * namespace shows any, and the goods' page has a copy of each shipped book. The exception is
     * {@link com.devscafe.citymustgrow.common.arms.WeaponItems#hidden}: the plain iron set's melee
     * weapons, bow and javelin, superseded but still registered.
     */
    static void everyItemOfTheModIsOnItsOwnPagesAndOnNoneOfVanillas(GameTestHelper helper) {
        var level = helper.getLevel();
        CreativeModeTabs.tryRebuildTabContents(level.enabledFeatures(), true, level.registryAccess());
        var shown = new TreeSet<String>();
        var strays = new TreeSet<String>();
        BuiltInRegistries.CREATIVE_MODE_TAB.entrySet().stream()
                .filter(tab -> tab.getValue().getType() == CreativeModeTab.Type.CATEGORY)
                .forEach(tab -> {
                    var page = tab.getKey().identifier();
                    tab.getValue().getDisplayItems().stream().map(stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()))
                            .filter(ItemGameTests::ours)
                            .forEach(item -> (ours(page) ? shown : strays).add(ours(page) ? item.getPath() : item.getPath() + " on " + page));
                });
        var missing = BuiltInRegistries.ITEM.keySet().stream().filter(ItemGameTests::ours).map(item -> item.getPath())
                .filter(item -> !shown.contains(item))
                .filter(item -> !com.devscafe.citymustgrow.common.arms.WeaponItems.hidden().contains(item)).sorted().toList();
        helper.assertTrue(strays.isEmpty(), "no vanilla page should show an item of the mod, found " + strays);
        helper.assertTrue(missing.isEmpty(), "every item of the mod should be on one of its own pages, missing " + missing);
        long books = CreativeTabs.GOODS.contents().stream().filter(stack -> stack.is(SkillBookItem.get())).count();
        helper.assertTrue(!Books.all().isEmpty() && books == Books.all().size(),
                "the goods' page should show each of the " + Books.all().size() + " shipped books, got " + books);
        helper.succeed();
    }

    private static boolean ours(net.minecraft.resources.Identifier id) {
        return id.getNamespace().equals(CityMustGrowApi.MOD_ID);
    }

    private static void assertEquippable(GameTestHelper helper, net.minecraft.world.item.Item item, EquipmentSlot slot) {
        var equippable = new ItemStack(item).get(DataComponents.EQUIPPABLE);
        helper.assertTrue(equippable != null && equippable.slot() == slot,
                "the piece should carry an EQUIPPABLE component for " + slot + ", found " + equippable);
    }
}
