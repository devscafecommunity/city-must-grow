package com.devscafe.citymustgrow.common.trade;

import com.devscafe.citymustgrow.core.trade.Quote;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

/**
 * What the market chest shows: five rows of goods with their prices in the lore, and a bottom
 * row with page arrows and the treasury. Display stacks only; they never leave the menu.
 */
final class MarketView {

    static final int ROWS = 6;
    static final int SIZE = ROWS * 9;
    static final int GOODS_PER_PAGE = 45;
    static final int PREVIOUS = 45;
    static final int INFO = 49;
    static final int NEXT = 53;

    /** One good on the page: its item and today's prices for one stack of it. */
    record Line(Item item, Quote quote) {
    }

    private MarketView() {
    }

    static List<ItemStack> render(List<Line> page, boolean hasPrevious, boolean hasNext, long treasury, int bonusBasisPoints) {
        var slots = new ArrayList<>(Collections.nCopies(SIZE, ItemStack.EMPTY));
        for (int i = 0; i < page.size(); i++) {
            slots.set(i, good(page.get(i)));
        }
        for (int slot = GOODS_PER_PAGE; slot < SIZE; slot++) {
            slots.set(slot, named(Items.GRAY_STAINED_GLASS_PANE, " ", List.of()));
        }
        if (hasPrevious) {
            slots.set(PREVIOUS, named(Items.ARROW, "Previous page", List.of()));
        }
        if (hasNext) {
            slots.set(NEXT, named(Items.ARROW, "Next page", List.of()));
        }
        slots.set(INFO, named(Items.EMERALD, "Treasury: " + treasury + " emeralds", List.of(
                "Your reputation: " + percent(bonusBasisPoints) + " on prices",
                "Fair trade improves it from the next day",
                "Left click: sell a stack, shift: sell all",
                "Right click: buy a stack, shift: buy " + MarketMenu.BULK_STACKS + " stacks")));
        return slots;
    }

    private static ItemStack good(Line line) {
        var quote = line.quote();
        var lore = new ArrayList<String>();
        lore.add("Village stock: " + quote.stock());
        lore.add("Price now: " + String.format(Locale.ROOT, "%.3f", quote.unitPrice()) + " emeralds each");
        lore.add("Sell " + quote.lot() + ": get " + quote.sellValue() + " emeralds");
        lore.add(quote.buyLot() > 0 ? "Buy " + quote.buyLot() + ": pay " + quote.buyCost() + " emeralds" : "None to spare for sale");
        var stack = new ItemStack(line.item());
        stack.set(DataComponents.LORE, lore(lore));
        return stack;
    }

    private static ItemStack named(Item item, String name, List<String> lines) {
        var stack = new ItemStack(item);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name).withStyle(style -> style.withItalic(false)));
        stack.set(DataComponents.LORE, lore(lines));
        return stack;
    }

    private static ItemLore lore(List<String> lines) {
        return new ItemLore(lines.stream()
                .<Component>map(line -> Component.literal(line).withStyle(ChatFormatting.GRAY).withStyle(style -> style.withItalic(false)))
                .toList());
    }

    private static String percent(int basisPoints) {
        return String.format(Locale.ROOT, "%+.2f%%", basisPoints / 100.0);
    }
}
