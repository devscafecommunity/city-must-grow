package com.devscafe.citymustgrow.core.cartography;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.village.Position;
import org.junit.jupiter.api.Test;

class RoadTest {

    @Test
    void a_road_is_three_columns_wide_along_its_line_from_one_end_to_the_other() {
        var road = Road.between(new Position(0, 64, 0), new Position(9, 70, 0));

        assertThat(road.length()).isEqualTo(10);
        assertThat(road.columns()).hasSize(30).allMatch(column -> column.y() == 64)
                .allMatch(column -> Math.abs(column.z()) <= Road.HALF_WIDTH);
        assertThat(road.columns().getFirst().x()).isZero();
        assertThat(road.columns().getLast().x()).isEqualTo(9);
    }

    @Test
    void a_road_that_runs_more_north_than_east_is_widened_east_and_west() {
        var road = Road.between(new Position(0, 64, 0), new Position(2, 64, -8));

        assertThat(road.length()).isEqualTo(9);
        assertThat(road.columns()).contains(new Position(-1, 64, 0), new Position(1, 64, 0), new Position(2, 64, -8))
                .doesNotHaveDuplicates();
    }

    @Test
    void a_road_gone_over_column_by_column_is_done_and_leaves_the_orders() {
        var road = Road.between(new Position(0, 64, 0), new Position(4, 64, 0));
        var orders = Orders.NONE.withRoads(list -> {
            list.add(road);
            return list;
        });

        var half = orders.roadAdvanced(0, 7);
        assertThat(half.roads()).singleElement().extracting(Road::laid).isEqualTo(7);
        assertThat(half.roads().getFirst().done()).isFalse();
        assertThat(half.roadAdvanced(0, 100).roads()).isEmpty();
        assertThat(road.advanced(100).laid()).isEqualTo(15);
        assertThat(new Road(road.from(), road.to(), -3).laid()).isZero();
    }
}
