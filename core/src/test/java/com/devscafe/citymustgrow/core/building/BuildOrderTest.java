package com.devscafe.citymustgrow.core.building;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Comparator;
import org.junit.jupiter.api.Test;

class BuildOrderTest {

    @Test
    void levels_the_ground_first_then_builds_bottom_up_clearing_each_layer_before_filling_it() {
        var hut = Blueprints.hut(4, 3, 4, Facing.WEST);

        var steps = BuildOrder.steps(hut);

        assertThat(steps).hasSize(2 * 16 + hut.placements().size());
        assertThat(steps.subList(0, 32)).allMatch(step -> step.kind() == Placement.Kind.FILL && step.y() < 0);
        assertThat(steps.subList(0, 32)).isSortedAccordingTo(Comparator.comparingInt(Placement::y));
        var build = steps.subList(32, steps.size());
        assertThat(build).isSortedAccordingTo(Comparator.comparingInt(Placement::y)
                .thenComparing(step -> step.kind() == Placement.Kind.AIR ? 0 : 1));
    }

    @Test
    void the_order_is_deterministic() {
        var hut = Blueprints.hut(5, 3, 4, Facing.SOUTH);

        assertThat(BuildOrder.steps(hut)).isEqualTo(BuildOrder.steps(hut));
    }
}
