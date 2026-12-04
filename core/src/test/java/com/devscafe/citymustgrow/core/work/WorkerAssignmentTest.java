package com.devscafe.citymustgrow.core.work;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class WorkerAssignmentTest {

    private static final ResourceId FARMER = ResourceId.parse("farmer");
    private static final ResourceId WOODCUTTER = ResourceId.parse("citymustgrow:woodcutter");

    private static Map<ResourceId, Integer> wanted(int farmers, int woodcutters) {
        var wanted = new LinkedHashMap<ResourceId, Integer>();
        wanted.put(FARMER, farmers);
        wanted.put(WOODCUTTER, woodcutters);
        return wanted;
    }

    @Test
    void fills_jobs_in_order_with_the_preferred_candidates() {
        var result = WorkerAssignment.assign(wanted(1, 2), Map.<String, ResourceId>of(), List.of("a", "b", "c", "d"));

        assertThat(result).containsExactly(Map.entry("a", FARMER), Map.entry("b", WOODCUTTER), Map.entry("c", WOODCUTTER));
    }

    @Test
    void current_workers_keep_their_job_even_if_others_are_now_preferred() {
        // "c" walked away to work: closer villagers must not take its job (and its half-done work).
        var current = Map.of("c", WOODCUTTER);

        var result = WorkerAssignment.assign(wanted(0, 1), current, List.of("a", "b", "c"));

        assertThat(result).containsExactly(Map.entry("c", WOODCUTTER));
    }

    @Test
    void workers_beyond_the_wanted_number_are_released() {
        var current = Map.of("a", WOODCUTTER, "b", WOODCUTTER);

        var result = WorkerAssignment.assign(wanted(0, 1), current, List.of("a", "b"));

        assertThat(result).containsExactly(Map.entry("a", WOODCUTTER));
    }

    @Test
    void workers_who_are_no_longer_candidates_lose_their_job() {
        var current = Map.of("gone", WOODCUTTER);

        var result = WorkerAssignment.assign(wanted(0, 1), current, List.of("a"));

        assertThat(result).containsExactly(Map.entry("a", WOODCUTTER));
    }

    @Test
    void a_worker_whose_job_is_no_longer_wanted_moves_to_an_open_job() {
        var current = Map.of("a", WOODCUTTER);

        var result = WorkerAssignment.assign(wanted(1, 0), current, List.of("a"));

        assertThat(result).containsExactly(Map.entry("a", FARMER));
    }
}
