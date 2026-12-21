package com.devscafe.citymustgrow.core.order;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.Collections;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Goods a village bought from a travelling merchant: paid ({@code emeralds}) on {@code placedDay},
 * they reach its stock at the start of {@code arrivalDay}, or earlier if the merchant's caravan is
 * walked there. Like a caravan's goods, they belong to nobody while on the road.
 */
public record MaterialOrder(VillageId village, NavigableMap<ResourceId, Long> goods, long emeralds, long placedDay,
                            long arrivalDay) {

    public MaterialOrder {
        Objects.requireNonNull(village, "village");
        goods = Collections.unmodifiableNavigableMap(new TreeMap<>(goods));
        if (goods.isEmpty() || goods.values().stream().anyMatch(units -> units <= 0) || emeralds < 0
                || arrivalDay <= placedDay) {
            throw new IllegalArgumentException("an order brings some goods, costs no less than nothing and takes a day");
        }
    }

    /** Number of items carried. */
    public long size() {
        return goods.values().stream().mapToLong(Long::longValue).sum();
    }
}
