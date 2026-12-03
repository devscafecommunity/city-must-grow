package com.devscafe.citymustgrow.core.village;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PositionTest {

    @Test
    void horizontal_distance_ignores_height() {
        assertThat(new Position(0, 0, 0).horizontalDistanceSquared(new Position(3, 100, 4))).isEqualTo(25);
    }

    @Test
    void orders_by_x_then_z_then_y() {
        assertThat(new Position(0, 9, 1)).isLessThan(new Position(1, 0, 0));
        assertThat(new Position(0, 9, 0)).isLessThan(new Position(0, 0, 1));
    }
}
