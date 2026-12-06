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
        assertThat(steps.subList(0, 32)).allMatch(step -> step.kind().levels() && step.y() < 0);
        // R2.3: stone under the edge, soil inside.
        assertThat(steps.subList(0, 32)).allMatch(step -> (step.kind() == Placement.Kind.FOUNDATION)
                == BuildOrder.isEdge(hut, step.x(), step.z()));
        assertThat(steps.subList(0, 32)).isSortedAccordingTo(Comparator.comparingInt(Placement::y));
        var build = steps.subList(32, steps.size());
        assertThat(build).isSortedAccordingTo(Comparator.comparingInt(Placement::y)
                .thenComparing(step -> step.kind() == Placement.Kind.AIR ? 0 : 1));
    }

    @Test
    void the_body_goes_up_roof_last_and_the_details_go_in_once_it_stands() {
        var placements = new java.util.ArrayList<>(Blueprints.hut(4, 3, 4, Facing.NORTH).placements());
        var door = new Placement(1, 1, 0, 2, Placement.Kind.DETAIL);
        var torch = new Placement(2, 1, 1, 3, Placement.Kind.DETAIL);
        placements.removeIf(placement -> placement.x() == 1 && placement.y() == 1 && placement.z() == 0
                || placement.x() == 2 && placement.y() == 1 && placement.z() == 1);
        placements.add(door);
        placements.add(torch);
        var hut = new Blueprint(Blueprints.ID, 4, 3, 4, placements, java.util.Map.of(1, Blueprints.PLANKS,
                2, com.devscafe.citymustgrow.api.ResourceId.parse("oak_door"), 3,
                com.devscafe.citymustgrow.api.ResourceId.parse("torch")), Facing.NORTH);

        var steps = BuildOrder.steps(hut);

        var roof = steps.stream().filter(step -> step.kind() == Placement.Kind.SOLID && step.y() == 2).toList();
        assertThat(steps.subList(steps.size() - 2, steps.size())).containsExactly(door, torch);
        assertThat(steps.indexOf(roof.getLast())).isLessThan(steps.indexOf(door));
        assertThat(steps.stream().filter(step -> step.kind() == Placement.Kind.SOLID && step.y() == 1)
                .mapToInt(steps::indexOf).max().orElseThrow()).isLessThan(steps.indexOf(roof.getFirst()));
        assertThat(hut.bill()).containsEntry(com.devscafe.citymustgrow.api.ResourceId.parse("oak_door"), 1L);
    }

    @Test
    void the_order_is_deterministic() {
        var hut = Blueprints.hut(5, 3, 4, Facing.SOUTH);

        assertThat(BuildOrder.steps(hut)).isEqualTo(BuildOrder.steps(hut));
    }
}
