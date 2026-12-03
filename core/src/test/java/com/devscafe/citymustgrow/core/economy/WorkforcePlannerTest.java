package com.devscafe.citymustgrow.core.economy;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.List;
import java.util.Map;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

class WorkforcePlannerTest {

    private static final ResourceId FARMER = ResourceId.parse("farmer");
    private static final ResourceId MINER = ResourceId.parse("citymustgrow:miner");
    private static final ResourceId WOODCUTTER = ResourceId.parse("citymustgrow:woodcutter");

    private static final Map<ResourceId, Double> WEIGHTS = Map.of(FARMER, 0.5, WOODCUTTER, 0.3, MINER, 0.2);

    @Test
    void splits_population_proportionally_to_weights() {
        assertThat(WorkforcePlanner.plan(10, WEIGHTS))
                .containsExactlyInAnyOrderEntriesOf(Map.of(FARMER, 5, WOODCUTTER, 3, MINER, 2));
    }

    @Test
    void leftover_workers_go_to_the_largest_remainders_with_id_order_breaking_ties() {
        // 4 * (0.5, 0.3, 0.2) = 2.0, 1.2, 0.8 -> floors 2,1,0 ; one left -> miner (0.8 remainder)
        assertThat(WorkforcePlanner.plan(4, WEIGHTS))
                .containsExactlyInAnyOrderEntriesOf(Map.of(FARMER, 2, WOODCUTTER, 1, MINER, 1));
        // equal weights and remainders: the smaller id wins
        assertThat(WorkforcePlanner.plan(1, Map.of(WOODCUTTER, 1.0, MINER, 1.0)))
                .containsExactlyInAnyOrderEntriesOf(Map.of(MINER, 1, WOODCUTTER, 0));
    }

    @Test
    void no_jobs_or_no_people_means_nobody_works() {
        assertThat(WorkforcePlanner.plan(0, WEIGHTS).values()).allMatch(count -> count == 0);
        assertThat(WorkforcePlanner.plan(5, Map.of())).isEmpty();
    }

    @Test
    void jobs_with_zero_weight_get_nobody() {
        assertThat(WorkforcePlanner.plan(9, Map.of(FARMER, 1.0, MINER, 0.0)))
                .containsExactlyInAnyOrderEntriesOf(Map.of(FARMER, 9, MINER, 0));
    }

    @Property
    void everyone_is_assigned_exactly_once(@ForAll @IntRange(max = 500) int population,
                                           @ForAll @IntRange(min = 1, max = 100) int a,
                                           @ForAll @IntRange(min = 0, max = 100) int b) {
        var plan = WorkforcePlanner.plan(population, Map.of(FARMER, (double) a, MINER, (double) b));

        assertThat(plan.values().stream().mapToInt(Integer::intValue).sum()).isEqualTo(population);
    }

    @Test
    void plan_is_sorted_by_job_id() {
        assertThat(List.copyOf(WorkforcePlanner.plan(10, WEIGHTS).keySet())).isSorted();
    }
}
