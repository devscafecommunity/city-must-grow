package com.devscafe.citymustgrow.core.economy;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Stockpile;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * Pays a cost from a stockpile, all or nothing. Specific items are taken first, then tag costs
 * from the members the village has most of; an item is never counted for two costs.
 */
public final class Payment {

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
        var available = new LinkedHashMap<>(stock.snapshot());
        var withdrawals = new TreeMap<ResourceId, Long>();
        var ordered = new TreeMap<MaterialKey, Long>(Comparator.comparing((MaterialKey key) -> key instanceof MaterialKey.Tag)
                .thenComparing(Comparator.naturalOrder()));
        ordered.putAll(cost);
        for (var entry : ordered.entrySet()) {
            long missing = allocate(entry.getKey(), entry.getValue(), available, withdrawals, groups);
            if (missing > 0) {
                return null;
            }
        }
        return withdrawals;
    }

    /** Reserves {@code amount} of {@code key} from {@code available}; returns what could not be found. */
    private static long allocate(MaterialKey key, long amount, Map<ResourceId, Long> available,
                                 Map<ResourceId, Long> withdrawals, ItemGroups groups) {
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
