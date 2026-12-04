package com.devscafe.citymustgrow.core.village;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.NavigableMap;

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
        long randomState,
        long simulatedUntil) {
}
