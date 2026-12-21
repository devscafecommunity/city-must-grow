package com.devscafe.citymustgrow.core.formation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * The places of a formation, in its own frame (right, forward; the front rank's middle at the
 * origin): tables of where each man stands for each shape.
 */
class ShapeTest {

    private static final double E = 1e-9;

    private static double[][] table(Shape shape, int count) {
        return shape.slots(count).stream().map(slot -> new double[] {slot.right(), slot.forward(), slot.turn()})
                .toArray(double[][]::new);
    }

    private static void assertTable(Shape shape, int count, double[][] expected) {
        var got = table(shape, count);
        assertThat(got).hasNumberOfRows(expected.length);
        for (int i = 0; i < expected.length; i++) {
            for (int c = 0; c < 3; c++) {
                assertThat(got[i][c]).as("%s of %d, man %d, %s", shape, count, i, List.of("right", "forward", "turn").get(c))
                        .isCloseTo(expected[i][c], within(1e-6));
            }
        }
    }

    @Test
    void a_line_stands_ten_abreast_a_step_and_a_half_apart_and_the_rest_centred_in_a_second_rank() {
        assertTable(Shape.LINE, 3, new double[][] {{-1.5, 0, 0}, {0, 0, 0}, {1.5, 0, 0}});
        var twelve = table(Shape.LINE, 12);
        assertThat(IntStream.range(0, 10).mapToDouble(i -> twelve[i][1])).containsOnly(0.0);
        assertThat(twelve[0][0]).isCloseTo(-6.75, within(E));
        assertThat(twelve[9][0]).isCloseTo(6.75, within(E));
        // The two left over stand behind the middle.
        assertThat(twelve[10]).containsExactly(-0.75, -1.5, 0.0);
        assertThat(twelve[11]).containsExactly(0.75, -1.5, 0.0);
    }

    @Test
    void a_shield_wall_is_tight_eight_abreast_shoulder_to_shoulder() {
        assertTable(Shape.SHIELD_WALL, 4, new double[][] {{-1.5, 0, 0}, {-0.5, 0, 0}, {0.5, 0, 0}, {1.5, 0, 0}});
        var ten = table(Shape.SHIELD_WALL, 10);
        assertThat(ten[7][0]).isCloseTo(3.5, within(E));
        assertThat(ten[8]).containsExactly(-0.5, -1.0, 0.0);
    }

    @Test
    void loose_order_keeps_three_blocks_between_men() {
        assertTable(Shape.LOOSE, 2, new double[][] {{-1.5, 0, 0}, {1.5, 0, 0}});
        var nine = table(Shape.LOOSE, 9);
        assertThat(nine[8]).containsExactly(0.0, -3.0, 0.0);
    }

    @Test
    void a_column_marches_two_abreast() {
        assertTable(Shape.COLUMN, 5, new double[][] {
                {-0.75, 0, 0}, {0.75, 0, 0}, {-0.75, -1.5, 0}, {0.75, -1.5, 0}, {0, -3, 0}});
    }

    @Test
    void a_wedge_has_its_point_ahead_and_widens_by_two_a_rank() {
        assertTable(Shape.WEDGE, 6, new double[][] {
                {0, 0, 0}, {-1.5, -1.5, 0}, {0, -1.5, 0}, {1.5, -1.5, 0}, {-0.75, -3, 0}, {0.75, -3, 0}});
    }

    @Test
    void a_circle_faces_outwards_all_round_with_its_front_man_at_the_anchor() {
        // Four men: the ring is at least a step and a half wide.
        double r = 1.5;
        assertTable(Shape.CIRCLE, 4, new double[][] {
                {0, 0, 0}, {r, -r, 90}, {0, -2 * r, 180}, {-r, -r, 270}});
        // Twenty: the ring grows so they stand a step and a half apart along it.
        var twenty = Shape.CIRCLE.slots(20);
        double radius = 20 * 1.5 / (2 * Math.PI);
        assertThat(twenty.get(10).forward()).isCloseTo(-2 * radius, within(1e-6));
        double gap = Math.hypot(twenty.get(1).right() - twenty.get(0).right(), twenty.get(1).forward() - twenty.get(0).forward());
        assertThat(gap).isCloseTo(1.5, within(0.01));
    }

    @Test
    void one_man_stands_at_the_anchor_whatever_the_shape_and_none_take_no_place() {
        for (var shape : Shape.values()) {
            assertThat(shape.slots(1)).containsExactly(new Slot(0, 0, 0));
            assertThat(shape.slots(0)).isEmpty();
        }
    }

    @ParameterizedTest
    @EnumSource(Shape.class)
    void no_two_men_share_a_place_and_none_stands_ahead_of_the_front(Shape shape) {
        for (int count = 1; count <= 40; count++) {
            var slots = shape.slots(count);
            assertThat(slots).hasSize(count);
            assertThat(slots).allSatisfy(slot -> assertThat(slot.forward()).isLessThanOrEqualTo(E));
            for (int i = 0; i < slots.size(); i++) {
                for (int j = i + 1; j < slots.size(); j++) {
                    var a = slots.get(i);
                    var b = slots.get(j);
                    assertThat(Math.hypot(a.right() - b.right(), a.forward() - b.forward()))
                            .as("%s of %d: %d and %d", shape, count, i, j).isGreaterThan(0.9);
                }
            }
        }
    }

    @Test
    void a_shield_wall_is_tighter_than_a_line_and_a_line_tighter_than_loose_order() {
        assertThat(width(Shape.SHIELD_WALL, 8)).isLessThan(width(Shape.LINE, 8));
        assertThat(width(Shape.LINE, 8)).isLessThan(width(Shape.LOOSE, 8));
    }

    private static double width(Shape shape, int count) {
        var slots = shape.slots(count);
        return slots.stream().mapToDouble(Slot::right).max().orElseThrow() - slots.stream().mapToDouble(Slot::right).min().orElseThrow();
    }
}
