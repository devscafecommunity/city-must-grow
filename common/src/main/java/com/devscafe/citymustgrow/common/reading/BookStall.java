package com.devscafe.citymustgrow.common.reading;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;

/**
 * The travelling bookseller's skill books (decision livros): each day the stock loot table
 * {@code citymustgrow:books/bookseller_stock} is rolled with a seed of the world and the day, so
 * every player at that tavern sees the same books, and each is sold once at its own price.
 */
public final class BookStall {

    /** The bookseller's offers file, as the tavern names a traveller's wares. */
    public static final ResourceId WARES = ResourceId.parse("citymustgrow:visitor/bookseller");
    static final ResourceKey<LootTable> STOCK = ResourceKey.create(Registries.LOOT_TABLE,
            Identifier.fromNamespaceAndPath("citymustgrow", "books/bookseller_stock"));
    /** No book costs more than a stack of emeralds. */
    static final int MOST = 64;

    private BookStall() {
    }

    /** The books on sale on {@code day} (none while books are switched off in {@code level}). */
    public static List<MerchantOffer> offers(ServerLevel level, long day) {
        if (!Readings.on(level)) {
            return List.of();
        }
        var table = level.getServer().reloadableRegistries().getLootTable(STOCK);
        var params = new LootParams.Builder(level).create(LootContextParamSets.EMPTY);
        return table.getRandomItems(params, seed(level.getSeed(), day)).stream()
                .filter(stack -> Readings.book(stack).isPresent())
                .map(BookStall::offer)
                .toList();
    }

    /** One book for its price in emeralds, sold once. */
    static MerchantOffer offer(ItemStack book) {
        return new MerchantOffer(new ItemCost(Items.EMERALD, price(Readings.VALUABLES.worth(book))), book, 1, 0, 0.0F);
    }

    /** A book's price as a trade asks it: at least one emerald, at most a stack. */
    static int price(int worth) {
        return Math.clamp(worth, 1, MOST);
    }

    /** The day's roll: the same for a world and a day, another the next day. */
    static long seed(long world, long day) {
        return world * 0x9E3779B97F4A7C15L + day;
    }
}
