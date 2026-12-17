package com.devscafe.citymustgrow.common.worldgen;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SeatTest {

    private static final int SEA = 63;

    @Test
    void a_hall_sits_on_the_mean_of_the_ground_it_covers() {
        assertThat(Seat.of(new int[] {70, 70, 71, 72, 72}, false, SEA)).hasValue(71);
    }

    @Test
    void a_hall_at_the_sea_or_under_it_would_stand_in_a_moat_and_is_refused() {
        // A beach: the land rises from the shore, but the mean lies under the sea.
        assertThat(Seat.of(new int[] {62, 62, 63, 64, 61}, false, SEA)).isEmpty();
        assertThat(Seat.of(new int[] {63, 63, 63, 63, 63}, false, SEA)).hasValue(63);
    }

    @Test
    void water_under_any_point_or_a_steep_slope_is_no_place_for_a_village() {
        assertThat(Seat.of(new int[] {70, 70, 70}, true, SEA)).isEmpty();
        assertThat(Seat.of(new int[] {70, 70 + Seat.STEEPEST + 1}, false, SEA)).isEmpty();
        assertThat(Seat.of(new int[] {70, 70 + Seat.STEEPEST}, false, SEA)).isPresent();
        assertThat(Seat.of(new int[0], false, SEA)).isEmpty();
    }

    @Test
    void a_flat_world_under_its_own_low_sea_still_takes_villages() {
        assertThat(Seat.of(new int[] {-61, -61, -61}, false, -63)).hasValue(-61);
    }
}
