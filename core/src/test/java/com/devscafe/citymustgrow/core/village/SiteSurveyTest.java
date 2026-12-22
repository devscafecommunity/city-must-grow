package com.devscafe.citymustgrow.core.village;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.function.IntBinaryOperator;
import org.junit.jupiter.api.Test;

class SiteSurveyTest {

    private static final int SEA = 63;
    private static final int STEP = 16;
    private static final int SIZE = 13;
    private static final int OFFSET = 32;
    /** A top under the sea with water on it. */
    private static final int WATER = 40;

    /** A field whose sample at ({@code dx}, {@code dz}) blocks from the start has the top {@code tops} gives; {@link #WATER} is sea. */
    private static SiteSurvey.Field field(IntBinaryOperator tops) {
        var heights = new int[SIZE * SIZE];
        var wet = new boolean[SIZE * SIZE];
        for (int row = 0; row < SIZE; row++) {
            for (int column = 0; column < SIZE; column++) {
                int top = tops.applyAsInt((column - SIZE / 2) * STEP, (row - SIZE / 2) * STEP);
                heights[column + row * SIZE] = top;
                wet[column + row * SIZE] = top == WATER;
            }
        }
        return new SiteSurvey.Field(STEP, SIZE, heights, wet, SEA);
    }

    @Test
    void on_open_flat_land_the_village_stays_where_the_game_started_it() {
        var ranked = SiteSurvey.ranked(field((dx, dz) -> 70), OFFSET);

        assertThat(ranked).hasSize(25);
        assertThat(ranked.getFirst().dx()).isZero();
        assertThat(ranked.getFirst().dz()).isZero();
        assertThat(ranked.getFirst().landPercent()).isEqualTo(100);
        assertThat(ranked.getFirst().mostLevel()).isEqualTo(VillageLevel.CAPITAL);
    }

    @Test
    void a_start_in_the_water_moves_to_the_flat_dry_land_nearby() {
        // The sea west of x = 16, a plain east of it: the start itself is wet.
        var ranked = SiteSurvey.ranked(field((dx, dz) -> dx < 16 ? WATER : 70), OFFSET);

        assertThat(SiteSurvey.refusal(field((dx, dz) -> dx < 16 ? WATER : 70), 0, 0)).isEqualTo(SiteSurvey.Refusal.WATER);
        assertThat(ranked).isNotEmpty().allMatch(candidate -> candidate.dx() >= 16);
        // The farthest from the shore has the widest land.
        assertThat(ranked.getFirst().dx()).isEqualTo(32);
        assertThat(ranked.getFirst().dz()).isZero();
    }

    @Test
    void the_flat_side_of_a_cliff_is_chosen_over_its_broken_side() {
        // South of the start the land climbs four blocks every sample; north of it, a plain.
        var field = field((dx, dz) -> dz > 0 ? 70 + dz / 4 * 4 : 70);
        var best = SiteSurvey.ranked(field, OFFSET).getFirst();

        assertThat(best.dz()).isNegative();
        assertThat(best.landPercent()).isGreaterThan(SiteSurvey.candidate(field, 0, 2).landPercent());
    }

    @Test
    void open_sea_and_a_seabed_above_no_water_have_no_place_at_all() {
        assertThat(SiteSurvey.ranked(field((dx, dz) -> WATER), OFFSET)).isEmpty();
        assertThat(SiteSurvey.ranked(field((dx, dz) -> SEA - 1), OFFSET)).isEmpty();
        assertThat(SiteSurvey.refusal(field((dx, dz) -> SEA - 1), 0, 0)).isEqualTo(SiteSurvey.Refusal.BELOW_SEA);
    }

    @Test
    void a_rock_in_the_sea_is_no_land_for_a_village() {
        var field = field((dx, dz) -> dx == 0 && dz == 0 ? 70 : WATER);

        assertThat(SiteSurvey.ranked(field, OFFSET)).isEmpty();
        assertThat(SiteSurvey.refusal(field, 0, 0)).isEqualTo(SiteSurvey.Refusal.NO_LAND);
    }

    @Test
    void no_place_is_farther_from_the_start_than_asked() {
        // Good land only far east: within 32 blocks there is none, within 64 there is.
        var field = field((dx, dz) -> dx >= 48 ? 70 : WATER);

        assertThat(SiteSurvey.ranked(field, OFFSET)).isEmpty();
        assertThat(SiteSurvey.ranked(field, 64)).isNotEmpty()
                .allMatch(candidate -> Math.abs(candidate.dx()) <= 64 && Math.abs(candidate.dz()) <= 64);
        assertThat(SiteSurvey.ranked(field((dx, dz) -> 70), 0)).hasSize(1);
    }

    @Test
    void the_level_is_capped_by_the_land_the_place_has() {
        // An island of dry land of a given radius round the start.
        assertThat(SiteSurvey.mostLevel(field((dx, dz) -> 70), 0, 0)).isEqualTo(VillageLevel.CAPITAL);
        int small = SiteSurvey.mostLevel(field((dx, dz) -> dx * dx + dz * dz <= 20 * 20 ? 70 : WATER), 0, 0);
        int middling = SiteSurvey.mostLevel(field((dx, dz) -> dx * dx + dz * dz <= 50 * 50 ? 70 : WATER), 0, 0);
        int wide = SiteSurvey.mostLevel(field((dx, dz) -> dx * dx + dz * dz <= 90 * 90 ? 70 : WATER), 0, 0);

        assertThat(small).isLessThan(VillageLevel.CAPITAL);
        assertThat(middling).isBetween(small, VillageLevel.CAPITAL - 1);
        assertThat(wide).isEqualTo(VillageLevel.CAPITAL);
        // A wider island never holds less.
        int last = VillageLevel.HAMLET;
        for (int radius = 0; radius <= 96; radius += 8) {
            int reach = radius;
            int holds = SiteSurvey.mostLevel(field((dx, dz) -> dx * dx + dz * dz <= reach * reach ? 70 : WATER), 0, 0);
            assertThat(holds).isGreaterThanOrEqualTo(last);
            last = holds;
        }
    }

    @Test
    void the_same_land_gives_the_same_places_from_any_thread_in_any_order() throws Exception {
        var field = field((dx, dz) -> (dx * 31 + dz * 17) % 7 == 0 ? WATER : 66 + Math.floorMod(dx / 16 + dz / 32, 5));
        var expected = SiteSurvey.ranked(field, OFFSET);
        var asked = new ArrayList<Callable<List<SiteSurvey.Candidate>>>();
        for (int i = 0; i < 64; i++) {
            asked.add(() -> SiteSurvey.ranked(field, OFFSET));
        }
        try (var threads = Executors.newFixedThreadPool(8)) {
            for (var answer : threads.invokeAll(asked)) {
                assertThat(answer.get()).isEqualTo(expected);
            }
        }
        assertThat(expected).isSortedAccordingTo((one, other) -> Integer.compare(other.score(), one.score()));
    }

    /** Rings round a floor at 70 whose first {@code good} rings are flat land and the rest sea. */
    private static SiteSurvey.Rings rings(int good) {
        var tops = new int[6][8];
        var wet = new boolean[6][8];
        for (int ring = 0; ring < 6; ring++) {
            for (int point = 0; point < 8; point++) {
                tops[ring][point] = ring < good ? 70 : WATER;
                wet[ring][point] = ring >= good;
            }
        }
        return new SiteSurvey.Rings(70, tops, wet, SEA);
    }

    @Test
    void the_rings_of_land_round_a_site_cap_the_level_it_may_reach() {
        assertThat(SiteSurvey.mostLevel(rings(6))).isEqualTo(VillageLevel.CAPITAL);
        assertThat(SiteSurvey.landPercent(rings(6))).isEqualTo(100);
        assertThat(SiteSurvey.mostLevel(rings(0))).isEqualTo(VillageLevel.HAMLET);
        assertThat(SiteSurvey.landPercent(rings(0))).isZero();
        // Three good rings of five are six tenths: the fifth level still holds, the sixth (three of six) does not.
        assertThat(SiteSurvey.mostLevel(rings(3))).isEqualTo(5);
        int last = VillageLevel.HAMLET;
        for (int good = 0; good <= 6; good++) {
            assertThat(SiteSurvey.mostLevel(rings(good))).isGreaterThanOrEqualTo(last);
            last = SiteSurvey.mostLevel(rings(good));
        }
    }

    @Test
    void land_too_far_above_or_below_the_floor_is_not_land_a_village_builds_on() {
        var tops = new int[6][8];
        var wet = new boolean[6][8];
        for (int ring = 0; ring < 6; ring++) {
            java.util.Arrays.fill(tops[ring], 70 + 20);
        }
        assertThat(SiteSurvey.mostLevel(new SiteSurvey.Rings(70, tops, wet, SEA))).isEqualTo(VillageLevel.HAMLET);
        for (int ring = 0; ring < 6; ring++) {
            java.util.Arrays.fill(tops[ring], 70 + SiteSurvey.GENTLE);
        }
        assertThat(SiteSurvey.mostLevel(new SiteSurvey.Rings(70, tops, wet, SEA))).isEqualTo(VillageLevel.CAPITAL);
    }
}
