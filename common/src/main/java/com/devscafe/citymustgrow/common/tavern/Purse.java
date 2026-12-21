package com.devscafe.citymustgrow.common.tavern;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The emeralds a player carries (decision tavernas-e-mercenarios §6): what hires and wages are paid
 * from. Only what is in their inventory counts, never the village's stock.
 */
public final class Purse {

    private Purse() {
    }

    /** How many emeralds {@code player} carries. */
    public static int count(ServerPlayer player) {
        int count = 0;
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            var stack = inventory.getItem(slot);
            if (stack.is(Items.EMERALD)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    /** Takes {@code amount} emeralds from {@code player}, if they carry that many; whether it did. */
    public static boolean take(ServerPlayer player, int amount) {
        if (amount < 0 || count(player) < amount) {
            return false;
        }
        int left = amount;
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize() && left > 0; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(Items.EMERALD)) {
                int taken = Math.min(left, stack.getCount());
                stack.shrink(taken);
                left -= taken;
            }
        }
        inventory.setChanged();
        return true;
    }
}
