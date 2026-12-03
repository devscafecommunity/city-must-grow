package com.devscafe.citymustgrow.core.village;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Collections;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * Work physically delivered by villagers in loaded chunks since the last simulated day, per job,
 * in output units (e.g. one log). The daily abstract production only tops up what is missing,
 * so physical and abstract work never double count.
 */
public final class WorkLedger {

    private final TreeMap<ResourceId, Long> delivered = new TreeMap<>();

    public void recordDelivery(ResourceId job, long units) {
        if (units < 0) {
            throw new IllegalArgumentException("units must be >= 0: " + units);
        }
        delivered.merge(job, units, Long::sum);
    }

    public long delivered(ResourceId job) {
        return delivered.getOrDefault(job, 0L);
    }

    /** Returns what was delivered for {@code job} and clears it. */
    public long settle(ResourceId job) {
        var units = delivered.remove(job);
        return units == null ? 0 : units;
    }

    public void clear() {
        delivered.clear();
    }

    public NavigableMap<ResourceId, Long> entries() {
        return Collections.unmodifiableNavigableMap(new TreeMap<>(delivered));
    }

    void restore(NavigableMap<ResourceId, Long> entries) {
        delivered.putAll(entries);
    }
}
