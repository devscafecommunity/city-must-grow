package com.devscafe.citymustgrow.common.commerce;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.core.commerce.LuxuryGood;
import com.devscafe.citymustgrow.core.commerce.LuxuryGoods;
import com.devscafe.citymustgrow.core.village.Landscape;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemLore;

/**
 * The goods of no use but their worth as items (decision comercios §3), one for each good of the
 * core's table: plain items that do nothing, whose lore says where they are made. Each loader
 * registers {@link #all()} in its own window and {@link #bind binds} what it registered.
 */
public final class LuxuryItems {

    /** A good's registry key and how to make its item. */
    public record Entry(LuxuryGood good, ResourceKey<Item> key) {

        public Item create() {
            return LuxuryItems.create(good, key);
        }
    }

    private static final Map<Identifier, Item> BOUND = new LinkedHashMap<>();

    private LuxuryItems() {
    }

    /** Every good of the shipped table, by item id. */
    public static List<Entry> all() {
        return LuxuryGoods.STANDARD.goods().stream()
                .map(good -> new Entry(good, ResourceKey.create(Registries.ITEM,
                        Identifier.fromNamespaceAndPath(good.item().namespace(), good.item().path()))))
                .toList();
    }

    public static void bind(Entry entry, Item registered) {
        synchronized (BOUND) {
            BOUND.put(entry.key().identifier(), registered);
        }
    }

    /** Every registered good, in the table's order (the creative tab). */
    public static List<Item> items() {
        synchronized (BOUND) {
            return List.copyOf(BOUND.values());
        }
    }

    /** The registered item of the good {@code path} ({@code silk}). */
    public static Item get(String path) {
        synchronized (BOUND) {
            return Optional.ofNullable(BOUND.get(Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, path)))
                    .orElseThrow(() -> new IllegalStateException("good " + path + " is not registered yet"));
        }
    }

    static Item create(LuxuryGood good, ResourceKey<Item> key) {
        return new Item(new Item.Properties().setId(key).rarity(Rarity.UNCOMMON).component(DataComponents.LORE, lore(good)));
    }

    /** «Made in the jungle, the cherry groves» and «Of no use, but worth its weight». */
    static ItemLore lore(LuxuryGood good) {
        MutableComponent places = Component.empty();
        var origins = new ArrayList<>(good.origins());
        for (int i = 0; i < origins.size(); i++) {
            if (i > 0) {
                places.append(Component.literal(", "));
            }
            places.append(Component.translatable(landscapeKey(origins.get(i))));
        }
        return new ItemLore(List.of(
                Component.translatable("citymustgrow.goods.from", places).withStyle(style -> style.withItalic(false)
                        .withColor(ChatFormatting.GRAY)),
                Component.translatable("citymustgrow.goods.worth").withStyle(ChatFormatting.DARK_GRAY)));
    }

    /** The lang key of a landscape's name. */
    public static String landscapeKey(Landscape landscape) {
        return "citymustgrow.landscape." + landscape.name().toLowerCase(Locale.ROOT);
    }
}
