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
        if (target < 0 || targetPerVillager < 0 || target > PriceCurve.MAX_TARGET || targetPerVillager > PriceCurve.MAX_TARGET) {
            throw new IllegalArgumentException("targets must be within 0.." + PriceCurve.MAX_TARGET + " for " + item);
        }
        PriceCurve.requireBasePrice(basePrice);
    }

    /** The price curve for a village of this size. */
    public PriceCurve curve(int population) {
        return curve(population, 0);
    }

    /** The price curve for a village of this size that also wants {@code demand} more units (buildings, food days). */
    public PriceCurve curve(int population, long demand) {
        return new PriceCurve(basePrice,
                Math.clamp(target + targetPerVillager * population + Math.max(0, demand), 1, PriceCurve.MAX_TARGET));
    }
}
