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
        Optional<Storehouse> storehouse,
        List<Lot> lots,
        Optional<Construction.State> construction,
        Life.State life,
        long randomState,
        long simulatedUntil,
        int level,
        Census.State census,
        List<Construction.State> parallelWorks) {

    public VillageSnapshot {
        parallelWorks = List.copyOf(parallelWorks);
    }

    /** A village doing one work at a time at most. */
    public VillageSnapshot(VillageId id, String name, VillageSite site, int population, int homes,
                           NavigableMap<ResourceId, Long> stock, NavigableMap<ResourceId, Integer> workforce,
                           NavigableMap<ResourceId, Policies.JobModifier> jobModifiers,
                           NavigableMap<ResourceId, Long> rulesLastFired, NavigableMap<ResourceId, Long> workDelivered,
                           Optional<Storehouse> storehouse, List<Lot> lots, Optional<Construction.State> construction,
                           Life.State life, long randomState, long simulatedUntil, int level, Census.State census) {
        this(id, name, site, population, homes, stock, workforce, jobModifiers, rulesLastFired, workDelivered, storehouse,
                lots, construction, life, randomState, simulatedUntil, level, census, List.of());
    }

    /** A hamlet: the level every village starts at. */
    public VillageSnapshot(VillageId id, String name, VillageSite site, int population, int homes,
                           NavigableMap<ResourceId, Long> stock, NavigableMap<ResourceId, Integer> workforce,
                           NavigableMap<ResourceId, Policies.JobModifier> jobModifiers,
                           NavigableMap<ResourceId, Long> rulesLastFired, NavigableMap<ResourceId, Long> workDelivered,
                           Optional<Storehouse> storehouse, List<Lot> lots, Optional<Construction.State> construction,
                           Life.State life, long randomState, long simulatedUntil) {
        this(id, name, site, population, homes, stock, workforce, jobModifiers, rulesLastFired, workDelivered, storehouse,
                lots, construction, life, randomState, simulatedUntil, VillageLevel.HAMLET, Census.State.EMPTY);
    }

    public VillageSnapshot withLevel(int reached) {
        return new VillageSnapshot(id, name, site, population, homes, stock, workforce, jobModifiers, rulesLastFired,
                workDelivered, storehouse, lots, construction, life, randomState, simulatedUntil, reached, census, parallelWorks);
    }

    /** The same village with these people (a snapshot read before villages had a census has none). */
    public VillageSnapshot withCensus(Census.State people) {
        return new VillageSnapshot(id, name, site, population, homes, stock, workforce, jobModifiers, rulesLastFired,
                workDelivered, storehouse, lots, construction, life, randomState, simulatedUntil, level, people, parallelWorks);
    }

    /** The same village with these works under way besides its first. */
    public VillageSnapshot withParallelWorks(List<Construction.State> others) {
        return new VillageSnapshot(id, name, site, population, homes, stock, workforce, jobModifiers, rulesLastFired,
                workDelivered, storehouse, lots, construction, life, randomState, simulatedUntil, level, census, others);
    }
}
