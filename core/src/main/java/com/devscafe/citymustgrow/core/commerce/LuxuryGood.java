package com.devscafe.citymustgrow.core.commerce;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Landscape;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * A good that has no use but its worth (silk, spices, salt...): the villages of its landscapes make
 * it, every other village wants it. Its price is the market's, on the usual curve: plenty where it is
 * made, scarce and dear where it is not, which is what a trade run lives on.
 *
 * @param item        the item
 * @param origins     the landscapes whose villages make it
 * @param perVillager units a villager of those villages makes in a day
 * @param cap         the most a village keeps of what it makes: beyond it the makers stop
 */
public record LuxuryGood(ResourceId item, Set<Landscape> origins, double perVillager, long cap) {

    public LuxuryGood {
        Objects.requireNonNull(item, "item");
        if (origins.isEmpty()) {
            throw new IllegalArgumentException("a good is made somewhere: " + item);
        }
        if (!(perVillager >= 0) || cap < 0) {
            throw new IllegalArgumentException("need a rate and a cap of at least 0 for " + item);
        }
        origins = Set.copyOf(EnumSet.copyOf(origins));
    }

    /** Whether the villages of {@code landscape} make it. */
    public boolean madeIn(Landscape landscape) {
        return origins.contains(landscape);
    }
}
