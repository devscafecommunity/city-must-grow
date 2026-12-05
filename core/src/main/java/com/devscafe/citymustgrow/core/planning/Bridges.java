package com.devscafe.citymustgrow.core.planning;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Stockpile;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * What a bridge costs: each column of deck ({@link Footpaths#bridges}) is a plank, laid at the
 * water's surface by the cartographer. Planks in the stock first, of any wood; else a log (the
 * rest of it goes in the railings and the piles).
 */
public final class Bridges {

    private static final List<ResourceId> PLANKS = woods("planks");
    private static final List<ResourceId> LOGS = woods("log");

    private Bridges() {
    }

    /** The bill for one column of deck, if the stock can pay it. */
    public static Optional<Map<ResourceId, Long>> cost(Stockpile stock) {
        return PLANKS.stream().filter(item -> stock.amount(item) >= 1).findFirst()
                .or(() -> LOGS.stream().filter(item -> stock.amount(item) >= 1).findFirst())
                .map(item -> Map.of(item, 1L));
    }

    /** Takes one column's bill from the stock; false (nothing taken) if it cannot pay. */
    public static boolean pay(Stockpile stock) {
        var bill = cost(stock);
        bill.ifPresent(items -> items.forEach(stock::withdrawUpTo));
        return bill.isPresent();
    }

    private static List<ResourceId> woods(String part) {
        return List.of("oak", "spruce", "birch", "dark_oak", "acacia", "jungle", "cherry", "mangrove").stream()
                .map(wood -> ResourceId.parse(wood + "_" + part))
                .toList();
    }
}
