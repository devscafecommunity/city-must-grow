package com.devscafe.citymustgrow.core.defense;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

class WallTraceTest {

    private static final int SIDE = 40;

    private static boolean[] shape(java.util.function.BiPredicate<Integer, Integer> inside) {
        var shape = new boolean[SIDE * SIDE];
        for (int z = 0; z < SIDE; z++) {
            for (int x = 0; x < SIDE; x++) {
                shape[x + z * SIDE] = inside.test(x, z);
            }
        }
        return shape;
    }

    private static void assertSideBySide(List<int[]> loop) {
        for (int i = 0; i < loop.size(); i++) {
            var a = loop.get(i);
            var b = loop.get((i + 1) % loop.size());
            assertThat(Math.abs(a[0] - b[0]) + Math.abs(a[1] - b[1]))
                    .as("cells %d and %d of the wall touch by a side", i, i + 1).isEqualTo(1);
        }
    }

    /** How many times the wall changes direction going round. */
    private static int turns(List<int[]> loop) {
        int turns = 0;
        for (int i = 0; i < loop.size(); i++) {
            var a = loop.get(i);
            var b = loop.get((i + 1) % loop.size());
            var c = loop.get((i + 2) % loop.size());
            if (b[0] - a[0] != c[0] - b[0] || b[1] - a[1] != c[1] - b[1]) {
                turns++;
            }
        }
        return turns;
    }

    @Test
    void a_square_is_walled_along_its_edge() {
        var loops = WallTrace.loops(shape((x, z) -> x >= 10 && x <= 29 && z >= 10 && z <= 29), SIDE, SIDE);

        assertThat(loops).hasSize(1);
        var loop = loops.getFirst();
        assertThat(loop).hasSize(4 * 19);
        assertSideBySide(loop);
        assertThat(turns(loop)).isEqualTo(4);
        assertThat(loop).allMatch(cell -> cell[0] == 10 || cell[0] == 29 || cell[1] == 10 || cell[1] == 29);
    }

    @Test
    void bumps_and_dents_of_the_edge_are_walled_straight_across() {
        // A square whose edge wobbles a block in and out all the way round.
        var rough = shape((x, z) -> {
            int wobble = (x + z) % 3 == 0 ? 1 : 0;
            return x >= 10 - wobble && x <= 29 + wobble && z >= 10 - wobble && z <= 29 + wobble;
        });

        var loop = WallTrace.loops(rough, SIDE, SIDE).getFirst();

        assertSideBySide(loop);
        assertThat(turns(loop)).as("the wall does not follow every wobble").isLessThanOrEqualTo(12);
        // It stays within the tolerance of the edge.
        assertThat(loop).allMatch(cell -> cell[0] >= 7 && cell[0] <= 32 && cell[1] >= 7 && cell[1] <= 32);
        assertThat(loop).noneMatch(cell -> cell[0] > 12 && cell[0] < 27 && cell[1] > 12 && cell[1] < 27);
    }

    @Test
    void a_slanted_edge_is_an_even_flight_of_steps() {
        // A triangle: its long edge runs two across for each one down.
        var loop = WallTrace.loops(shape((x, z) -> x >= 4 && z >= 4 && x - 4 + 2 * (z - 4) <= 30), SIDE, SIDE).getFirst();

        assertSideBySide(loop);
        // Along the slant no run of the wall is longer than three cells: steps, not long jogs.
        var slant = loop.stream().filter(cell -> cell[0] > 6 && cell[1] > 6).toList();
        assertThat(slant).isNotEmpty();
        var rows = new java.util.TreeMap<Integer, Integer>();
        slant.forEach(cell -> rows.merge(cell[1], 1, Integer::sum));
        assertThat(rows.values()).allMatch(run -> run <= 4);
        var columns = new java.util.TreeMap<Integer, Integer>();
        slant.forEach(cell -> columns.merge(cell[0], 1, Integer::sum));
        assertThat(columns.values()).allMatch(run -> run <= 2);
    }

    @Test
    void two_parts_apart_have_a_wall_each_and_a_lone_cell_is_its_own() {
        var loops = WallTrace.loops(shape((x, z) -> (x >= 2 && x <= 8 && z >= 2 && z <= 8) || (x == 30 && z == 30)), SIDE, SIDE);

        assertThat(loops).hasSize(2);
        assertThat(loops.get(1)).hasSize(1);
        assertThat(new HashSet<>(loops.get(0).stream().map(cell -> cell[0] + "," + cell[1]).toList())).hasSize(24);
    }

    @Test
    void a_shape_one_cell_thin_is_walked_there_and_back() {
        var loop = WallTrace.loops(shape((x, z) -> z == 5 && x >= 3 && x <= 20), SIDE, SIDE).getFirst();

        assertSideBySide(loop);
        assertThat(loop).allMatch(cell -> cell[1] == 5 && cell[0] >= 3 && cell[0] <= 20);
    }
}
