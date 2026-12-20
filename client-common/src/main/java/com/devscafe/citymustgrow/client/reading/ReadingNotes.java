package com.devscafe.citymustgrow.client.reading;

import com.devscafe.citymustgrow.protocol.ReadingView;

/**
 * The player's reading as the server last sent it (decision livros §7): the sheet's reading tab
 * and its perks tab read it. Sent before the sheet each time it is opened, and after each use of a book.
 */
public final class ReadingNotes {

    private static volatile ReadingView latest = ReadingView.NONE;

    private ReadingNotes() {
    }

    public static ReadingView latest() {
        return latest;
    }

    public static void update(ReadingView view) {
        latest = view;
    }

    private static final net.minecraft.resources.Identifier BOOK = net.minecraft.resources.Identifier.fromNamespaceAndPath(
            "citymustgrow", "skill_book");
    private static final net.minecraft.resources.Identifier BOOKMARK = net.minecraft.resources.Identifier.fromNamespaceAndPath(
            "citymustgrow", "bookmark");

    /** A skill book with a bookmark in it the player carries, as their inventory has it, for its icon; empty if none. */
    public static net.minecraft.world.item.ItemStack carried() {
        var player = net.minecraft.client.Minecraft.getInstance().player;
        var bookmark = net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE.getValue(BOOKMARK);
        if (player == null || bookmark == null) {
            return net.minecraft.world.item.ItemStack.EMPTY;
        }
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            var stack = inventory.getItem(slot);
            if (net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(BOOK) && stack.has(bookmark)) {
                return stack;
            }
        }
        return net.minecraft.world.item.ItemStack.EMPTY;
    }

    /** Whether the perk {@code id} was learned from a book. */
    public static boolean learned(String id) {
        return latest.perks().contains(id);
    }
}
