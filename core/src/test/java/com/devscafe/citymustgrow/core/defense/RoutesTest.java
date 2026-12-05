package com.devscafe.citymustgrow.core.defense;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.List;
import org.junit.jupiter.api.Test;

class RoutesTest {

    private static final Position CENTER = new Position(0, 64, 0);

    private static Position at(int x, int z) {
        return new Position(x, 64, z);
    }

    @Test
    void the_perimeter_goes_round_the_outer_buildings_outside_their_walls() {
        var buildings = List.of(at(-20, -20), at(20, -20), at(20, 20), at(-20, 20), at(5, 5), at(-3, 8));

        var route = Routes.perimeter(CENTER, buildings, 4, 8);

        assertThat(route).hasSizeGreaterThanOrEqualTo(16);
        // Every point lies outside the square of the outer buildings, none far beyond it.
        assertThat(route).allMatch(point -> Math.max(Math.abs(point.x()), Math.abs(point.z())) >= 20
                && Math.max(Math.abs(point.x()), Math.abs(point.z())) <= 24);
        // Consecutive points are a few blocks apart: a walkable chain, not a jump across the village.
        for (int i = 0; i < route.size(); i++) {
            var next = route.get((i + 1) % route.size());
            assertThat(Math.sqrt(route.get(i).horizontalDistanceSquared(next))).isLessThanOrEqualTo(10);
        }
    }

    @Test
    void buildings_in_a_line_or_too_few_make_no_perimeter() {
        assertThat(Routes.perimeter(CENTER, List.of(at(0, 0), at(5, 0), at(10, 0)), 4, 8)).isEmpty();
        assertThat(Routes.perimeter(CENTER, List.of(at(0, 0), at(5, 5)), 4, 8)).isEmpty();
    }

    @Test
    void the_hull_keeps_only_the_outer_corners() {
        var hull = Routes.hull(List.of(at(0, 0), at(10, 0), at(10, 10), at(0, 10), at(5, 5), at(5, 0)));

        assertThat(hull).containsExactlyInAnyOrder(at(0, 0), at(10, 0), at(10, 10), at(0, 10));
    }

    @Test
    void next_is_the_point_after_the_nearest_either_way_round() {
        var route = Routes.ring(CENTER, 10, 4);

        assertThat(Routes.next(route, route.get(3), 1)).isEqualTo(route.get(0));
        assertThat(Routes.next(route, route.get(0), -1)).isEqualTo(route.get(3));
    }
}
