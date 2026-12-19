package com.devscafe.citymustgrow.client.map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.devscafe.citymustgrow.client.map.RoutePlanner.Point;
import java.util.List;
import org.junit.jupiter.api.Test;

class KingdomMapTest {

    @Test
    void a_view_turns_world_points_to_the_screen_and_back() {
        var view = new MapView(100, -50, 2, Math.toRadians(30), 64, 64);
        var screen = view.toScreen(120, -10);
        var world = view.toWorld(screen[0], screen[1]);
        assertThat(world[0]).isCloseTo(120, within(1e-9));
        assertThat(world[1]).isCloseTo(-10, within(1e-9));
        var north = MapView.north(0, 0, 1, 50, 50);
        assertThat(north.toScreen(10, 0)).containsExactly(60, 50);
        assertThat(north.toScreen(0, -10)).containsExactly(50, 40);
    }

    @Test
    void zoom_keeps_within_bounds_and_a_pan_moves_the_world_with_the_pointer() {
        var view = MapView.north(0, 0, 1, 50, 50);
        assertThat(view.zoomed(1000).scale()).isEqualTo(MapView.MOST_SCALE);
        assertThat(view.zoomed(0.0001).scale()).isEqualTo(MapView.LEAST_SCALE);
        var panned = view.panned(10, 0);
        // Dragging right brings what was left of the middle to it.
        assertThat(panned.centerX()).isCloseTo(-10, within(1e-9));
        assertThat(view.reach(100, 100)).isCloseTo(Math.hypot(100, 100) / 2, within(1e-9));
    }

    @Test
    void a_long_way_round_by_road_beats_the_land_but_not_a_short_walk() {
        // A road from (0, 10) east to (200, 10).
        var road = List.of(new Point(0, 10), new Point(100, 10), new Point(200, 10));
        var route = RoutePlanner.plan(new Point(0, 0), new Point(200, 0), List.of(road));
        assertThat(route.points().getFirst()).isEqualTo(new Point(0, 0));
        assertThat(route.destination()).isEqualTo(new Point(200, 0));
        assertThat(route.onRoad()).isCloseTo(200, within(1e-6));
        assertThat(route.points()).contains(new Point(0, 10), new Point(200, 10));

        var near = RoutePlanner.plan(new Point(0, 0), new Point(5, 0), List.of(road));
        assertThat(near.points()).containsExactly(new Point(0, 0), new Point(5, 0));
        assertThat(near.onRoad()).isZero();

        var noRoads = RoutePlanner.plan(new Point(0, 0), new Point(30, 40), List.of());
        assertThat(noRoads.length()).isCloseTo(50, within(1e-9));
    }

    @Test
    void the_next_step_is_the_next_turning_point_and_the_place_is_reached_close_by() {
        var road = List.of(new Point(0, 10), new Point(100, 10), new Point(200, 10));
        var route = RoutePlanner.plan(new Point(0, 0), new Point(200, 0), List.of(road));
        var step = RoutePlanner.next(route, 50, 10);
        assertThat(step.arrived()).isFalse();
        assertThat(step.toward()).isEqualTo(new Point(100, 10));
        assertThat(step.bearing(50, 10)).isEqualTo(2); // east
        assertThat(step.remaining()).isCloseTo(50 + 100 + 10, within(1e-6));
        assertThat(RoutePlanner.next(route, 199, 1).arrived()).isTrue();
    }

    @Test
    void the_same_roads_give_the_same_route() {
        var roads = List.of(List.of(new Point(0, 0), new Point(50, 50)), List.of(new Point(50, 50), new Point(100, 0)));
        assertThat(RoutePlanner.plan(new Point(-5, 0), new Point(105, 0), roads))
                .isEqualTo(RoutePlanner.plan(new Point(-5, 0), new Point(105, 0), roads));
    }
}
