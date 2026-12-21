package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.connectPlayer;

import com.devscafe.citymustgrow.common.item.Wearables;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EquipmentSlot;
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

    private static void assertEquippable(GameTestHelper helper, net.minecraft.world.item.Item item, EquipmentSlot slot) {
        var equippable = new ItemStack(item).get(DataComponents.EQUIPPABLE);
        helper.assertTrue(equippable != null && equippable.slot() == slot,
                "the piece should carry an EQUIPPABLE component for " + slot + ", found " + equippable);
    }
}
