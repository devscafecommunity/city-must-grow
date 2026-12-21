package com.devscafe.citymustgrow.core.economy;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Stockpile;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * Pays a cost from a stockpile, all or nothing. Specific items are taken first, then tag costs
 * from the members the village has most of; an item is never counted for two costs. Cobblestone
 * is paid in stone the mason has cut first ({@link #CUT_STONE}): a cut block, squared and wasting
 * nothing, does the work of {@link #CUT_STONE_WORTH} rough ones.
 */
public final class Payment {

    public static final ResourceId COBBLESTONE = ResourceId.of("minecraft", "cobblestone");
    /** What a mason makes of cobblestone. */
    public static final ResourceId CUT_STONE = ResourceId.of("minecraft", "stone_bricks");
    /** Cobblestone one cut block pays for. */
    public static final long CUT_STONE_WORTH = 2;

    private Payment() {
    }

    public static boolean canPay(Stockpile stock, Map<MaterialKey, Long> cost, ItemGroups groups) {
        return plan(stock, cost, groups) != null;
    }

    public static boolean tryPay(Stockpile stock, Map<MaterialKey, Long> cost, ItemGroups groups) {
        var withdrawals = plan(stock, cost, groups);
        if (withdrawals == null) {
            return false;
        }
        withdrawals.forEach(stock::withdrawUpTo);
        return true;
    }

    /** The withdrawals that pay the cost, or null if the stock cannot. */
    private static Map<ResourceId, Long> plan(Stockpile stock, Map<MaterialKey, Long> cost, ItemGroups groups) {
        var withdrawals = new TreeMap<ResourceId, Long>();
        return allocateAll(stock, cost, groups, withdrawals).isEmpty() ? withdrawals : null;
    }

    /**
     * What the stock still lacks to pay the cost, per key, counted as {@link #tryPay} would pay
     * (specific items first, cut stone for cobblestone, an item never counted twice); empty when it can pay.
     */
    public static Map<MaterialKey, Long> missing(Stockpile stock, Map<MaterialKey, Long> cost, ItemGroups groups) {
        return allocateAll(stock, cost, groups, new TreeMap<>());
    }

    /** Allocates every cost from the stock into {@code withdrawals}; returns what each key could not find. */
    private static Map<MaterialKey, Long> allocateAll(Stockpile stock, Map<MaterialKey, Long> cost, ItemGroups groups,
                                                      Map<ResourceId, Long> withdrawals) {
        var available = new LinkedHashMap<>(stock.snapshot());
        var ordered = new TreeMap<MaterialKey, Long>(Comparator.comparing((MaterialKey key) -> key instanceof MaterialKey.Tag)
                .thenComparing(Comparator.naturalOrder()));
        ordered.putAll(cost);
        var lacking = new TreeMap<MaterialKey, Long>();
        for (var entry : ordered.entrySet()) {
            long missing = allocate(entry.getKey(), entry.getValue(), available, withdrawals, groups);
            if (missing > 0) {
                lacking.put(entry.getKey(), missing);
            }
        }
        return lacking;
    }

    /** Reserves {@code amount} of {@code key} from {@code available}; returns what could not be found. */
    private static long allocate(MaterialKey key, long amount, Map<ResourceId, Long> available,
                                 Map<ResourceId, Long> withdrawals, ItemGroups groups) {
        if (key instanceof MaterialKey.Item item && item.id().equals(COBBLESTONE)) {
            long cut = Math.min(available.getOrDefault(CUT_STONE, 0L), amount / CUT_STONE_WORTH);
            if (cut > 0) {
                available.merge(CUT_STONE, -cut, Long::sum);
                withdrawals.merge(CUT_STONE, cut, Long::sum);
                amount -= cut * CUT_STONE_WORTH;
            }
        }
        var candidates = available.entrySet().stream()
                .filter(entry -> entry.getValue() > 0 && matches(key, entry.getKey(), groups))
                .sorted(Map.Entry.<ResourceId, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .map(Map.Entry::getKey)
                .toList();
        long missing = amount;
        for (var item : candidates) {
            long take = Math.min(missing, available.get(item));
            available.merge(item, -take, Long::sum);
            withdrawals.merge(item, take, Long::sum);
            missing -= take;
        }
        return missing;
    }

    private static boolean matches(MaterialKey key, ResourceId item, ItemGroups groups) {
        return switch (key) {
            case MaterialKey.Item specific -> specific.id().equals(item);
            case MaterialKey.Tag tag -> groups.contains(tag.id(), item);
        };
    }
}
