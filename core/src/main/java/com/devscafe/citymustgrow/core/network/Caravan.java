package com.devscafe.citymustgrow.core.network;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.Collections;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Goods on the road: they already left {@code from}'s stock and reach {@code to}'s at the start of
 * {@code arrivalDay}. While travelling they belong to nobody, which is what keeps trade honest:
 * nothing is counted twice and nothing vanishes.
 */
public record Caravan(VillageId from, VillageId to, NavigableMap<ResourceId, Long> goods, long departureDay,
                      long arrivalDay) {

    public Caravan {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        goods = Collections.unmodifiableNavigableMap(new TreeMap<>(goods));
        if (arrivalDay <= departureDay) {
            throw new IllegalArgumentException("a journey takes at least a day");
        }
    }

    public static Caravan of(VillageId from, VillageId to, Map<ResourceId, Long> goods, long departureDay, long arrivalDay) {
        return new Caravan(from, to, new TreeMap<>(goods), departureDay, arrivalDay);
    }

    /** Number of items carried. */
    public long size() {
        return goods.values().stream().mapToLong(Long::longValue).sum();
    }

    public boolean involves(VillageId village) {
        return from.equals(village) || to.equals(village);
    }
}
