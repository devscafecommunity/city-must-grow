package com.devscafe.citymustgrow.common.bandit;

import com.devscafe.citymustgrow.common.reading.Readings;
import com.devscafe.citymustgrow.core.power.Valuables;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;

/**
 * What a player carries that bandits would take (decision bandidos-e-desvantagem §2.4): emeralds,
 * diamonds, netherite, enchanted things, rare things and the book they are reading, in every slot (worn and held too).
 */
public final class PlayerValuables {

    private static final int BLOCK = 9;

    private PlayerValuables() {
    }

    public static Valuables of(ServerPlayer player) {
        var inventory = player.getInventory();
        int emeralds = 0;
        int gems = 0;
        int netherite = 0;
        int enchanted = 0;
        int rare = 0;
        int reading = 0;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            var stack = inventory.getItem(slot);
            if (stack.isEmpty()) {
                continue;
            }
            emeralds += count(stack, Items.EMERALD, Items.EMERALD_BLOCK);
            gems += count(stack, Items.DIAMOND, Items.DIAMOND_BLOCK);
            netherite += count(stack, Items.NETHERITE_INGOT, Items.NETHERITE_BLOCK);
            boolean magic = stack.isEnchanted() || stack.is(Items.ENCHANTED_BOOK);
            enchanted += magic ? 1 : 0;
            Rarity rarity = stack.getOrDefault(DataComponents.RARITY, Rarity.COMMON);
            rare += !magic && rarity.ordinal() >= Rarity.RARE.ordinal() ? 1 : 0;
            // The book they are in the middle of: a scholar's prize, worth more to them than its price (decision livros).
            reading += Readings.VALUABLES.inProgress(player, stack) ? 1 : 0;
        }
        return new Valuables(emeralds, gems, netherite, enchanted, rare, reading);
    }

    private static int count(ItemStack stack, net.minecraft.world.item.Item one, net.minecraft.world.item.Item block) {
        return stack.is(one) ? stack.getCount() : stack.is(block) ? stack.getCount() * BLOCK : 0;
    }
}
