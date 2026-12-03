package com.devscafe.citymustgrow.core.village;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Collections;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/** How many villagers currently hold each job. Sorted by job id; empty jobs are not kept. */
public final class Workforce {

    private final TreeMap<ResourceId, Integer> assignments = new TreeMap<>();

    public void assign(Map<ResourceId, Integer> plan) {
        plan.values().forEach(Workforce::requireNonNegative);
        assignments.clear();
        plan.forEach((job, count) -> {
            if (count > 0) {
                assignments.put(job, count);
            }
        });
    }

    public int workers(ResourceId job) {
        return assignments.getOrDefault(job, 0);
    }

    public int total() {
        return assignments.values().stream().mapToInt(Integer::intValue).sum();
    }

    public NavigableMap<ResourceId, Integer> assignments() {
        return Collections.unmodifiableNavigableMap(new TreeMap<>(assignments));
    }

    private static void requireNonNegative(int count) {
        if (count < 0) {
            throw new IllegalArgumentException("worker count must be >= 0: " + count);
        }
    }
}
