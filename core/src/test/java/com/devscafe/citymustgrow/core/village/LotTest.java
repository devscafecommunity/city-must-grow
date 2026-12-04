package com.devscafe.citymustgrow.core.village;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devscafe.citymustgrow.api.ResourceId;
import org.junit.jupiter.api.Test;

class LotTest {

    private static final ResourceId HOUSE = ResourceId.parse("citymustgrow:house");

    private static Lot lot(int x, int z, int width, int depth) {
        return new Lot(HOUSE, new Position(x, 64, z), width, depth);
    }

    @Test
    void lots_overlap_when_their_areas_plus_the_margin_touch() {
        var a = lot(0, 0, 5, 5); // x 0..4

        assertThat(a.overlaps(lot(5, 0, 5, 5), 0)).isFalse();
        assertThat(a.overlaps(lot(5, 0, 5, 5), 1)).isTrue();
        assertThat(a.overlaps(lot(7, 0, 5, 5), 2)).isFalse();
        assertThat(a.overlaps(lot(2, 2, 1, 1), 0)).isTrue();
    }

    @Test
    void horizontal_distance_is_measured_to_the_closest_point_of_the_lot() {
        var a = lot(10, -2, 4, 4); // x 10..13, z -2..1

        assertThat(a.distanceSquaredTo(new Position(0, 0, 0))).isEqualTo(100);
        assertThat(a.distanceSquaredTo(new Position(11, 99, 0))).isZero();
    }

    @Test
    void size_must_be_positive() {
        assertThatThrownBy(() -> lot(0, 0, 0, 3)).isInstanceOf(IllegalArgumentException.class);
    }
}
