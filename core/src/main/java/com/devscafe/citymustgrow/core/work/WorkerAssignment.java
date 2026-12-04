package com.devscafe.citymustgrow.core.work;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Decides which candidate does which job. Workers who already hold a job keep it while it is
 * still wanted (so a woodcutter is not replaced mid-tree just because another villager walked
 * closer); open places are filled with the remaining candidates in order of preference.
 */
public final class WorkerAssignment {

    private WorkerAssignment() {
    }

    /**
     * @param wanted     workers wanted per job, in priority order
     * @param current    jobs held right now
     * @param candidates who may work, most preferred first
     * @return the new assignment, in candidate order
     */
    public static <W> Map<W, ResourceId> assign(Map<ResourceId, Integer> wanted, Map<W, ResourceId> current,
                                                List<W> candidates) {
        var open = new LinkedHashMap<>(wanted);
        var chosen = new HashMap<W, ResourceId>();
        candidates.stream()
                .filter(current::containsKey)
                .filter(worker -> open.getOrDefault(current.get(worker), 0) > 0)
                .forEach(worker -> take(open, chosen, worker, current.get(worker)));
        candidates.stream()
                .filter(worker -> !chosen.containsKey(worker))
                .forEach(worker -> open.entrySet().stream()
                        .filter(job -> job.getValue() > 0)
                        .findFirst()
                        .ifPresent(job -> take(open, chosen, worker, job.getKey())));
        var ordered = new LinkedHashMap<W, ResourceId>();
        candidates.stream().filter(chosen::containsKey).forEach(worker -> ordered.put(worker, chosen.get(worker)));
        return ordered;
    }

    private static <W> void take(Map<ResourceId, Integer> open, Map<W, ResourceId> chosen, W worker, ResourceId job) {
        open.merge(job, -1, Integer::sum);
        chosen.put(worker, job);
    }
}
