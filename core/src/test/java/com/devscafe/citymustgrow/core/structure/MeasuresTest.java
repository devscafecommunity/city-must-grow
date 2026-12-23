package com.devscafe.citymustgrow.core.structure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class MeasuresTest {

    @Test
    void a_house_is_measured_by_what_is_in_its_cells() {
        var plan = Houses.plan(9, 11, 4);
        var grid = plan.grid();

        var measures = Measures.of(plan);

        int windows = Houses.cells(grid, Role.WINDOW).size();
        int walls = Houses.cells(grid, Role.WALL).size() + Houses.cells(grid, Role.BASE).size()
                + Houses.cells(grid, Role.BEAM).size();
        assertThat(measures.get(Measures.FOOTPRINT)).isEqualTo(99);
        assertThat(measures.get(Measures.HEIGHT)).isEqualTo(grid.height());
        assertThat(measures.get(Measures.WINDOWS)).isEqualTo(windows);
        assertThat(measures.get(Measures.WINDOW_SHARE)).isCloseTo((double) windows / (windows + walls), within(1e-9));
        assertThat(measures.get(Measures.BEDS)).isEqualTo(1);
        assertThat(measures.get(Measures.LIGHTS)).isEqualTo(plan.anchors(Anchor.Kind.LIGHT).size());
        // The room is the box less its walls (eaves, and a porch where there is one, are not floor).
        assertThat(measures.get(Measures.FLOOR)).isBetween(30.0, 63.0);
        assertThat(measures.get(Measures.FLOOR_PER_BED)).isEqualTo(measures.get(Measures.FLOOR));
        assertThat(measures.get(Measures.BLOCKS_PER_BED)).isEqualTo(measures.get(Measures.BLOCKS));
        assertThat(measures.get(Measures.ROOF_SHARE)).isBetween(0.1, 0.5);
        assertThat(measures.get(Measures.DOOR_OFFSET)).isBetween(0.0, 1.0);
    }

    @Test
    void a_bed_takes_two_cells_of_the_floor_it_stands_on() {
        // Before the rooms are furnished: what furnishes them takes floor too, and not the same in both.
        var one = Measures.of(((Outcome.Built) new HouseGenerator().shell(Houses.recipe(9, 9, 7))).plan());
        var three = Measures.of(((Outcome.Built) new HouseGenerator().shell(Houses.recipe(9, 9, 7).formed(1, 3))).plan());

        // The same box and the same floor: only what stands on it changed.
        assertThat(three.get(Measures.FLOOR)).isEqualTo(one.get(Measures.FLOOR));
        double floor = one.get(Measures.FLOOR);
        assertThat(one.get(Measures.FREE_FLOOR) * floor - three.get(Measures.FREE_FLOOR) * floor).isCloseTo(4, within(1e-6));
        assertThat(three.get(Measures.FLOOR_PER_BED)).isCloseTo(floor / 3, within(1e-9));
    }

    @Test
    void an_upper_floor_is_floor_too() {
        var below = Measures.of(Houses.plan(11, 11, 3));
        var storeyed = Measures.of(((Outcome.Built) Structures.generate(Houses.recipe(11, 11, 3).formed(2, 2))).plan());

        assertThat(storeyed.get(Measures.FLOOR)).isGreaterThan(below.get(Measures.FLOOR));
        assertThat(storeyed.get(Measures.HEIGHT)).isGreaterThan(below.get(Measures.HEIGHT));
    }
}
