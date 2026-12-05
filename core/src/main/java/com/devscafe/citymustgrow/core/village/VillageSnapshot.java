package com.devscafe.citymustgrow.core.village;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.List;
import java.util.NavigableMap;
import java.util.Optional;

/**
 * Immutable copy of a village's state. Safe to hand to worker threads and to compare in tests:
 * two villages with equal snapshots will evolve identically.
 */
public record VillageSnapshot(
        VillageId id,
        String name,
        VillageSite site,
        int population,
        int homes,
        NavigableMap<ResourceId, Long> stock,
        NavigableMap<ResourceId, Integer> workforce,
        NavigableMap<ResourceId, Policies.JobModifier> jobModifiers,
        NavigableMap<ResourceId, Long> rulesLastFired,
        NavigableMap<ResourceId, Long> workDelivered,
        Optional<Storehouse.State> storehouse,
        List<Lot> lots,
        Optional<Construction.State> construction,
        Life.State life,
        long randomState,
        long simulatedUntil) {
}
