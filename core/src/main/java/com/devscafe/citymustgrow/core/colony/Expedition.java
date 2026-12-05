package com.devscafe.citymustgrow.core.colony;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.Collections;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * Colonists on the road (R2.28, R2.29): already out of their origin's population and stock, and
 * nobody's until they arrive on {@code arrivalDay} and found the colony at {@code site}.
 *
 * @param people the settlers and their guards
 * @param llamas pack animals that go with them
 * @param kit    food and materials they carry
 */
public record Expedition(VillageId origin, ColonyBook.Site site, int people, int llamas,
                         NavigableMap<ResourceId, Long> kit, long departureDay, long arrivalDay) {

    public Expedition {
        if (people < 1 || arrivalDay <= departureDay) {
            throw new IllegalArgumentException("an expedition has people and takes at least a day");
        }
        kit = Collections.unmodifiableNavigableMap(new TreeMap<>(kit));
    }
}
