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

    @Test
    void an_improvement_takes_the_old_floor_from_under_its_garden() {
        var old = Blueprints.hut(4, 3, 4, Facing.WEST);
        var lot = new com.devscafe.citymustgrow.core.village.Lot(Blueprints.ID,
                new com.devscafe.citymustgrow.core.village.Position(10, 63, 10), 4, 4);
        // The new building is all garden: soil where there is none, and nothing else.
        var placements = new java.util.ArrayList<Placement>();
        for (int z = 0; z < 4; z++) {
            for (int x = 0; x < 4; x++) {
                placements.add(new Placement(x, 0, z, Placement.NO_STATE, Placement.Kind.FILL));
            }
        }
        var garden = new Blueprint(Blueprints.ID, 4, 3, 4, java.util.List.copyOf(placements), java.util.Map.of(), Facing.WEST);

        var steps = BuildOrder.upgrade(garden, lot, 0, old, lot, 0);

        // Every block of the old hut goes, its floor too, and soil is put where the floor was.
        long built = old.placements().stream().filter(placement -> placement.kind().builds()).count();
        assertThat(steps.stream().filter(step -> step.kind() == Placement.Kind.AIR)).hasSize((int) built);
        assertThat(steps.stream().filter(step -> step.kind() == Placement.Kind.AIR && step.y() == 0)).hasSize(16);
        var last = steps.subList(steps.size() - 16, steps.size());
        assertThat(last).allMatch(step -> step.kind() == Placement.Kind.FILL && step.y() == 0);
    }

    @Test
    void an_improvement_builds_the_new_and_then_takes_away_what_is_left_of_the_old() {
        var old = Blueprints.hut(4, 5, 4, Facing.WEST);
        var oldLot = new com.devscafe.citymustgrow.core.village.Lot(Blueprints.ID,
                new com.devscafe.citymustgrow.core.village.Position(10, 63, 10), 4, 4);
        var better = Blueprints.hut(6, 3, 6, Facing.WEST);
        var lot = new com.devscafe.citymustgrow.core.village.Lot(Blueprints.ID,
                new com.devscafe.citymustgrow.core.village.Position(9, 63, 9), 6, 6);

        var steps = BuildOrder.upgrade(better, lot, 0, old, oldLot, 0);

        // The old hut stands two layers higher than the new one: its upper walls (12) and its roof (16) are left.
        var build = BuildOrder.steps(better);
        assertThat(steps).hasSize(build.size() + 12 + 16).startsWith(build.toArray(Placement[]::new));
        var leftovers = steps.subList(build.size(), steps.size());
        assertThat(leftovers).allMatch(step -> step.kind() == Placement.Kind.AIR && step.y() >= 3);
        assertThat(leftovers).isSortedAccordingTo(Comparator.comparingInt(Placement::y).reversed());
        assertThat(leftovers).contains(new Placement(1, 4, 1, Placement.NO_STATE, Placement.Kind.AIR),
                new Placement(4, 3, 4, Placement.NO_STATE, Placement.Kind.AIR));
    }

    @Test
    void nothing_is_left_of_an_old_building_the_new_one_covers() {
        var old = Blueprints.hut(4, 3, 4, Facing.WEST);
        var better = Blueprints.hut(6, 3, 6, Facing.WEST);
        var oldLot = new com.devscafe.citymustgrow.core.village.Lot(Blueprints.ID,
                new com.devscafe.citymustgrow.core.village.Position(10, 63, 10), 4, 4);
        var lot = new com.devscafe.citymustgrow.core.village.Lot(Blueprints.ID,
                new com.devscafe.citymustgrow.core.village.Position(9, 63, 9), 6, 6);

        assertThat(BuildOrder.upgrade(better, lot, 2, old, oldLot, 1)).isEqualTo(BuildOrder.steps(better));
    }

    @Test
    void a_demolition_takes_everything_down_from_the_top_and_puts_soil_where_the_floor_was() {
        var hut = Blueprints.hut(3, 3, 3, Facing.WEST);

        var steps = BuildOrder.demolition(hut);

        // 26 blocks of shell come down (the hollow in the middle is no block), then 9 of soil.
        assertThat(steps).hasSize(26 + 9);
        var down = steps.subList(0, 26);
        assertThat(down).allMatch(step -> step.kind() == Placement.Kind.AIR);
        assertThat(down).isSortedAccordingTo(Comparator.comparingInt(Placement::y).reversed());
        assertThat(steps.subList(26, 35)).allMatch(step -> step.kind() == Placement.Kind.FILL && step.y() == 0);
    }

    @Test
    void an_improvement_takes_down_the_neighbour_joined_to_it_and_makes_its_ground_good() {
        var old = Blueprints.hut(3, 2, 3, Facing.WEST);
        var better = Blueprints.hut(5, 2, 3, Facing.WEST);
        var oldLot = new com.devscafe.citymustgrow.core.village.Lot(Blueprints.ID,
                new com.devscafe.citymustgrow.core.village.Position(10, 63, 10), 3, 3);
        var neighbourLot = new com.devscafe.citymustgrow.core.village.Lot(Blueprints.ID,
                new com.devscafe.citymustgrow.core.village.Position(14, 63, 10), 3, 3);
        var lot = new com.devscafe.citymustgrow.core.village.Lot(Blueprints.ID,
                new com.devscafe.citymustgrow.core.village.Position(10, 63, 10), 5, 3);

        var steps = BuildOrder.upgrade(better, lot, 0, java.util.List.of(new BuildOrder.Standing(old, oldLot, 0),
                new BuildOrder.Standing(old, neighbourLot, 0)));

        // The neighbour's west column (x 14) is under the new building; its other two (x 15, 16) are left over:
        // two layers of three blocks each to take down, then soil where their floor was.
        var build = BuildOrder.steps(better);
        assertThat(steps).startsWith(build.toArray(Placement[]::new)).hasSize(build.size() + 12 + 6);
        var leftovers = steps.subList(build.size(), steps.size());
        assertThat(leftovers).allMatch(step -> step.x() >= 5 && step.x() <= 6);
        assertThat(leftovers.subList(0, 12)).allMatch(step -> step.kind() == Placement.Kind.AIR);
        assertThat(leftovers.subList(12, 18)).allMatch(step -> step.kind() == Placement.Kind.FILL && step.y() == 0);
    }
}
