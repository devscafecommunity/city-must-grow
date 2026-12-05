package com.devscafe.citymustgrow.common.trade;

import java.util.List;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * A player's main inventory as the market sees it. Only plain stacks (no custom data: no names,
 * enchantments or damage) are goods, as in the village warehouse, so a player's own special
 * items are never sold by accident.
 */
public final class PlayerPurse {

    private final Player player;

    public PlayerPurse(Player player) {
        this.player = player;
    }

    public long count(Item item) {
        return slots().stream().filter(stack -> isPlain(stack, item)).mapToLong(ItemStack::getCount).sum();
    }

    /** How many more units of {@code item} fit in the main inventory. */
    public long room(Item item) {
        return slots().stream().mapToLong(stack -> space(stack, item)).sum();
    }

    /**
     * Whether a sale of {@code amount} units of {@code sold} can be paid in emeralds without dropping
     * any: an emerald slot or stack space is free, or the sale empties a stack of the good.
     */
    public boolean canBePaidAfterSelling(Item sold, long amount) {
        return room(Items.EMERALD) > 0 || slots().stream().anyMatch(stack -> isPlain(stack, sold) && stack.getCount() <= amount);
    }

    /** Removes {@code amount} plain units; callers never ask for more than {@link #count}. */
    public void take(Item item, long amount) {
        long left = amount;
        for (var stack : slots()) {
            if (left > 0 && isPlain(stack, item)) {
                int taken = (int) Math.min(left, stack.getCount());
                stack.shrink(taken);
                left -= taken;
            }
        }
        if (left > 0) {
            throw new IllegalStateException("took " + (amount - left) + " of " + amount + " " + item);
        }
        inventory().setChanged();
    }

    /** Adds {@code amount} units; what does not fit drops at the player's feet, never lost. */
    public void give(Item item, long amount) {
        long left = amount;
        while (left > 0) {
            int count = (int) Math.min(left, item.getDefaultMaxStackSize());
            inventory().placeItemBackInInventory(new ItemStack(item, count));
            left -= count;
        }
    }

    private Inventory inventory() {
        return player.getInventory();
    }

    private List<ItemStack> slots() {
        return inventory().getNonEquipmentItems();
    }

    private static long space(ItemStack stack, Item item) {
        if (stack.isEmpty()) {
            return item.getDefaultMaxStackSize();
        }
        return isPlain(stack, item) ? item.getDefaultMaxStackSize() - stack.getCount() : 0;
    }

    private static boolean isPlain(ItemStack stack, Item item) {
        return stack.is(item) && stack.getComponentsPatch().isEmpty();
    }
}
