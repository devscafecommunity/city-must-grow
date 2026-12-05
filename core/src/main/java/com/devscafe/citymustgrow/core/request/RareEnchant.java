package com.devscafe.citymustgrow.core.request;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Objects;

/**
 * A rare enchantment a request may ask for on top of the usual ones, from the data pack table: it
 * needs a villager of at least {@code minLevel}, is always applied (at {@code level}, never above
 * what the enchantment allows) when chosen, and costs {@code surcharge} more emeralds.
 */
public record RareEnchant(ResourceId enchantment, int minLevel, int level, long surcharge) {

    /** Mending goes with the last villager level, as an expensive option. */
    public static final ResourceId MENDING = ResourceId.parse("minecraft:mending");

    public RareEnchant {
        Objects.requireNonNull(enchantment, "enchantment");
        if (minLevel < 1 || minLevel > RequestOption.MAX_LEVEL) {
            throw new IllegalArgumentException("min_level must be within 1.." + RequestOption.MAX_LEVEL + " for " + enchantment);
        }
        if (level < 1 || level > 10) {
            throw new IllegalArgumentException("level must be within 1..10 for " + enchantment);
        }
        if (surcharge < 0 || surcharge > 1024) {
            throw new IllegalArgumentException("surcharge must be within 0..1024 for " + enchantment);
        }
    }
}
