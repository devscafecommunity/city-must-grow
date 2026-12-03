package com.devscafe.citymustgrow.core.economy;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Comparator;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * Splits a population across jobs proportionally to their weights using the largest remainder
 * method: everyone gets exactly one job, and ties are broken by job id so the plan is
 * deterministic.
 */
public final class WorkforcePlanner {

    private WorkforcePlanner() {
    }

    public static NavigableMap<ResourceId, Integer> plan(int population, Map<ResourceId, Double> weights) {
        var plan = new TreeMap<ResourceId, Integer>();
        double total = weights.values().stream().mapToDouble(Double::doubleValue).sum();
        var quotas = new TreeMap<ResourceId, Double>();
        weights.forEach((job, weight) -> quotas.put(job, total == 0 ? 0 : population * weight / total));
        quotas.forEach((job, quota) -> plan.put(job, (int) Math.floor(quota)));

        int leftover = total == 0 ? 0 : population - plan.values().stream().mapToInt(Integer::intValue).sum();
        quotas.entrySet().stream()
                .sorted(Comparator.comparing((Map.Entry<ResourceId, Double> e) -> e.getValue() - Math.floor(e.getValue()))
                        .reversed()
                        .thenComparing(Map.Entry::getKey))
                .limit(leftover)
                .forEach(e -> plan.merge(e.getKey(), 1, Integer::sum));
        return plan;
    }
}
