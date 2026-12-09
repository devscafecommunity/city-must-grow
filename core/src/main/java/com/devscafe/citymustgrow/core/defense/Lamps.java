package com.devscafe.citymustgrow.core.defense;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Stockpile;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Lighting the village's edge, where monsters would spawn. The spotter marks a dark spot with a
 * fence post on its rounds; the builder, between works, turns the post into a lamp if the village
 * can pay for it. Lamps grow prettier with the village ({@link VillageLevel}): a torch on a post,
 * then a lantern, then a tall lantern post. Only truly dark spots are marked (any lamp nearby lights
 * them), and a village has at most {@link #most} lamps for its level: lit, not flooded with torches.
 */
public final class Lamps {

    /** A spot this dark (block light) or darker is worth a lamp: monsters spawn at 0. */
    public static final int DARK = 3;
    /** Marks waiting for the builder, at most: the spotter marks no more until some are lit. */
    public static final int MOST_PENDING = 3;

    public enum Style {
        /** A torch on a fence post. */
        TORCH_POST,
        /** A lantern on a fence post. */
        LANTERN_POST,
        /** A lantern on a post two fences high. */
        TALL_LANTERN
    }

    private static final ResourceId TORCH = ResourceId.parse("torch");
    private static final List<ResourceId> FUEL = List.of(ResourceId.parse("coal"), ResourceId.parse("charcoal"));
    private static final ResourceId IRON = ResourceId.parse("iron_ingot");
    private static final List<ResourceId> LOGS = List.of(ResourceId.parse("oak_log"), ResourceId.parse("spruce_log"),
            ResourceId.parse("birch_log"), ResourceId.parse("dark_oak_log"), ResourceId.parse("acacia_log"),
            ResourceId.parse("jungle_log"), ResourceId.parse("cherry_log"), ResourceId.parse("mangrove_log"));

    private Lamps() {
    }

    /** The lamp a village of this level puts up: torches, lanterns from a town on, tall ones from a walled town. */
    public static Style styleFor(int level) {
        if (level >= VillageLevel.WALLED_TOWN) {
            return Style.TALL_LANTERN;
        }
        return level >= VillageLevel.TOWN ? Style.LANTERN_POST : Style.TORCH_POST;
    }

    /**
     * The most lamps a village of this level puts up; none before its town hall stands, when all
     * it has goes to the hall.
     */
    public static int most(int level) {
        return level < VillageLevel.VILLAGE ? 0 : 4 + 4 * level;
    }

    /** Whether the spotter marks another spot: few enough pending, and lamps to spare. */
    public static boolean marksMore(int pending, int lit, int level) {
        return pending < MOST_PENDING && pending + lit < most(level);
    }

    /**
     * What a lamp of this style takes from the stock, if it has it: the post (a log makes the fence
     * and its sticks), the light (a torch, else coal or charcoal and a bit of the log), and for a
     * lantern an iron ingot. Empty if the stock cannot pay.
     */
    public static Optional<Map<ResourceId, Long>> cost(Style style, Stockpile stock) {
        var bill = new LinkedHashMap<ResourceId, Long>();
        var log = LOGS.stream().filter(item -> stock.amount(item) >= 1).findFirst();
        if (log.isEmpty()) {
            return Optional.empty();
        }
        bill.put(log.get(), 1L);
        if (stock.amount(TORCH) >= 1) {
            bill.put(TORCH, 1L);
        } else {
            var fuel = FUEL.stream().filter(item -> stock.amount(item) >= 1).findFirst();
            if (fuel.isEmpty()) {
                return Optional.empty();
            }
            bill.put(fuel.get(), 1L);
        }
        if (style != Style.TORCH_POST) {
            if (stock.amount(IRON) < 1) {
                return Optional.empty();
            }
            bill.put(IRON, 1L);
        }
        return Optional.of(Map.copyOf(bill));
    }

    /**
     * The best lamp the village can pay for, up to its level's style: a village short of iron still
     * lights its edge with torches. Empty if it cannot pay even for a torch post.
     */
    public static Optional<Style> affordable(int level, Stockpile stock) {
        var best = styleFor(level);
        if (best != Style.TORCH_POST && cost(best, stock).isPresent()) {
            return Optional.of(best);
        }
        return cost(Style.TORCH_POST, stock).map(unused -> Style.TORCH_POST);
    }

    /** Takes the lamp's cost from the stock; false (nothing taken) if it cannot pay. */
    public static boolean pay(Style style, Stockpile stock) {
        var bill = cost(style, stock);
        bill.ifPresent(items -> items.forEach(stock::withdrawUpTo));
        return bill.isPresent();
    }
}
