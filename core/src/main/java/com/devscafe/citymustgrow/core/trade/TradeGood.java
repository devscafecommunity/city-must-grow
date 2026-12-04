package com.devscafe.citymustgrow.core.trade;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Objects;

/**
 * A good the village trades, as data packs define it: its base price in emeralds and how much
 * of it the village wants to keep ({@code target + targetPerVillager × population}). Below that
 * the good is scarce and dearer, above it cheaper.
 */
public record TradeGood(ResourceId item, double basePrice, long target, long targetPerVillager) {

    public TradeGood {
        Objects.requireNonNull(item, "item");
        if (target < 0 || targetPerVillager < 0) {
            throw new IllegalArgumentException("targets must be >= 0 for " + item);
        }
        PriceCurve.requireBasePrice(basePrice);
    }

    /** The price curve for a village of this size. */
    public PriceCurve curve(int population) {
        return new PriceCurve(basePrice, Math.max(1, target + targetPerVillager * population));
    }
}
