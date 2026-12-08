package com.devscafe.citymustgrow.core.village;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class LandTest {

    private static final Position CENTER = new Position(10, 64, -20);

    private static Position east(int blocks) {
        return new Position(CENTER.x() + blocks, 64, CENTER.z());
    }

    private static boolean has(Land land, Position column) {
        return land.contains(column.x(), column.z());
    }

    @Test
    void a_village_with_nothing_built_has_the_land_round_its_center() {
        var land = Land.around(CENTER);

        assertThat(has(land, CENTER)).isTrue();
        assertThat(has(land, east(Land.HEART))).isTrue();
        assertThat(has(land, east(Land.HEART + 1))).isFalse();
        assertThat(land.contains(CENTER.x() + 40, CENTER.z() + 40)).isFalse(); // round, not square
        assertThat(land.radius()).isEqualTo(Land.HEART);
        assertThat(land.center()).isEqualTo(CENTER);
    }

    @Test
    void the_land_reaches_out_round_what_the_village_has_built() {
        var land = Land.of(CENTER, List.of(east(80)), List.of());

        assertThat(has(land, east(80 + Land.REACH))).isTrue();
        assertThat(has(land, east(80 + Land.REACH + 1))).isFalse();
        assertThat(land.contains(CENTER.x() + 80, CENTER.z() + Land.REACH)).isTrue();
        assertThat(land.contains(CENTER.x() + 80 + Land.REACH, CENTER.z() + Land.REACH)).isFalse(); // round too
        // The other way it is still the heart alone.
        assertThat(has(land, east(-Land.HEART))).isTrue();
        assertThat(has(land, east(-Land.HEART - 1))).isFalse();
        assertThat(land.radius()).isEqualTo(80 + Land.REACH);
    }

    @Test
    void the_land_never_reaches_past_its_limit_from_the_center() {
        var land = Land.of(CENTER, List.of(east(120), east(400)), List.of());

        assertThat(has(land, east(Land.MAX_REACH))).isTrue();
        assertThat(has(land, east(Land.MAX_REACH + 1))).isFalse();
        assertThat(has(land, east(400))).isFalse();
        assertThat(land.radius()).isEqualTo(Land.MAX_REACH);
    }

    @Test
    void ground_nearer_to_another_village_is_not_this_ones() {
        var land = Land.of(CENTER, List.of(), List.of(east(60), CENTER));

        assertThat(has(land, east(29))).isTrue();
        assertThat(has(land, east(30))).isTrue(); // half way: both may have it
        assertThat(has(land, east(31))).isFalse();
        assertThat(has(land, east(-40))).isTrue();
    }

    @Test
    void a_village_far_away_takes_nothing() {
        var land = Land.of(CENTER, List.of(), List.of(east(2 * Land.MAX_REACH + 1)));

        assertThat(land.radius()).isEqualTo(Land.HEART);
    }

    @Test
    void the_edge_runs_all_round_the_land_and_nowhere_else() {
        var land = Land.of(CENTER, List.of(east(70)), List.of());
        var edge = land.edge();

        assertThat(edge).isNotEmpty().doesNotHaveDuplicates();
        assertThat(edge).allSatisfy(column -> {
            assertThat(has(land, column)).isTrue();
            assertThat(column.y()).isEqualTo(CENTER.y());
            boolean open = !land.contains(column.x() + 1, column.z()) || !land.contains(column.x() - 1, column.z())
                    || !land.contains(column.x(), column.z() + 1) || !land.contains(column.x(), column.z() - 1);
            assertThat(open).isTrue();
        });
        assertThat(edge).contains(east(-Land.HEART), east(70 + Land.REACH)).doesNotContain(CENTER, east(70));
    }

    @Test
    void a_round_land_of_one_block_is_a_cross_with_its_arms_as_edge() {
        var land = Land.around(CENTER, 1);

        assertThat(land.edge()).containsExactlyInAnyOrder(east(1), east(-1),
                new Position(CENTER.x(), 64, CENTER.z() + 1), new Position(CENTER.x(), 64, CENTER.z() - 1));
    }
}
