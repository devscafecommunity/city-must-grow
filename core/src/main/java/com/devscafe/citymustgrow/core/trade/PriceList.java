package com.devscafe.citymustgrow.core.trade;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Every good the villages trade, by item. The currency is never priced: emeralds are what
 * prices are paid in, so an entry for them is ignored. A later entry for the same item wins.
 */
public final class PriceList {

    public static final PriceList NONE = new PriceList(List.of());

    private final TreeMap<ResourceId, TradeGood> goods = new TreeMap<>();

    public PriceList(Collection<TradeGood> entries) {
        entries.stream()
                .filter(good -> !good.item().equals(Market.CURRENCY))
                .forEach(good -> goods.put(good.item(), good));
    }

    public Optional<TradeGood> find(ResourceId item) {
        return Optional.ofNullable(goods.get(item));
    }

    /** Sorted by item id. */
    public List<TradeGood> goods() {
        return List.copyOf(goods.values());
    }
}
