package com.devscafe.citymustgrow.client.market;

import com.devscafe.citymustgrow.protocol.MarketOffer.Good;
import com.devscafe.citymustgrow.protocol.MarketOffer.Interest;
import java.text.Collator;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * Which goods the market screen shows and in what order (R4.11): a category, a search and a sort,
 * then pages. Pure: the screen gives it how to tell a good's kind and name.
 */
public final class MarketBrowser {

    /** Tabs: everything, what the village asks for, then by kind of item. */
    public enum Category { ALL, WANTED, FOOD, BLOCKS, GEAR, OTHER }

    /** The server's order (what it wants first), by name, dearest first, most in stock first. */
    public enum Sort {
        USUAL, NAME, PRICE, STOCK;

        public Sort next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    private MarketBrowser() {
    }

    /**
     * The goods to show, in order.
     *
     * @param kind which of {@link Category#FOOD}, {@link Category#BLOCKS}, {@link Category#GEAR} or
     *             {@link Category#OTHER} a good is
     * @param name what the player reads as its name
     */
    public static List<Good> visible(List<Good> goods, Category category, String search, Sort sort,
                                     Function<Good, Category> kind, Function<Good, String> name) {
        var query = search.strip().toLowerCase(Locale.ROOT);
        var shown = goods.stream()
                .filter(good -> in(good, category, kind))
                .filter(good -> query.isEmpty() || name.apply(good).toLowerCase(Locale.ROOT).contains(query)
                        || good.item().toLowerCase(Locale.ROOT).contains(query));
        return switch (sort) {
            case USUAL -> shown.toList();
            case NAME -> {
                // Accents and case count after the letters: "Pão" before "Pedra", as in a dictionary.
                var collator = Collator.getInstance(Locale.ROOT);
                collator.setStrength(Collator.SECONDARY);
                yield shown.sorted(Comparator.comparing(name, collator)).toList();
            }
            case PRICE -> shown.sorted(Comparator.comparingLong(Good::milliPrice).reversed()).toList();
            case STOCK -> shown.sorted(Comparator.comparingLong(Good::stock).reversed()).toList();
        };
    }

    /** What the village asks for: what its works lack, and what it wants more of. */
    static boolean wanted(Good good) {
        return good.interest() == Interest.BUILDING || good.wanted() > 0;
    }

    private static boolean in(Good good, Category category, Function<Good, Category> kind) {
        return switch (category) {
            case ALL -> true;
            case WANTED -> wanted(good);
            default -> kind.apply(good) == category;
        };
    }

    /** Pages of {@code perPage} for {@code count} goods: at least one, empty or not. */
    public static int pages(int count, int perPage) {
        return Math.max(1, (count + perPage - 1) / perPage);
    }

    /** The goods on page {@code page} (clamped to the pages there are). */
    public static List<Good> page(List<Good> goods, int page, int perPage) {
        int from = Math.clamp((long) page, 0, pages(goods.size(), perPage) - 1) * perPage;
        return goods.subList(Math.min(from, goods.size()), Math.min(from + perPage, goods.size()));
    }
}
