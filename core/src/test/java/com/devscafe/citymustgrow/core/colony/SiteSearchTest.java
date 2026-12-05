package com.devscafe.citymustgrow.core.colony;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.colony.SiteSearch.Rejection;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SiteSearchTest {

    private static final VillageId ORIGIN = new VillageId(new UUID(2, 1));
    private static final Position CENTER = new Position(0, 64, 0);
    private static final ColonySettings SETTINGS = ColonySettings.DEFAULT.withEnabled(true);

    private final FakeProbe probe = new FakeProbe();
    private final SiteSearch search = new SiteSearch(SETTINGS, 42L);

    private Rejection why(Position spot) {
        return search.judge(probe, CENTER, spot, List.of()).rejection().orElse(null);
    }

    private static final Position SPOT = new Position(300, 64, 0);

    @Test
    void candidates_are_the_same_every_time_and_within_the_allowed_distances() {
        for (int i = 0; i < search.candidates(); i++) {
            var spot = search.candidate(ORIGIN, CENTER, i);
            double distance = Math.sqrt(CENTER.horizontalDistanceSquared(spot));

            assertThat(spot).isEqualTo(search.candidate(ORIGIN, CENTER, i));
            assertThat(distance).isBetween(SETTINGS.minDistance() - 2.0, SETTINGS.maxDistance() + 2.0);
        }
        assertThat(search.candidate(ORIGIN, CENTER, 3))
                .isNotEqualTo(new SiteSearch(SETTINGS, 43L).candidate(ORIGIN, CENTER, 3));
    }

    @Test
    void candidates_differ_between_villages_and_spread_around_the_origin() {
        var other = new VillageId(new UUID(2, 2));
        assertThat(search.candidate(ORIGIN, CENTER, 5)).isNotEqualTo(search.candidate(other, CENTER, 5));
        var spots = java.util.stream.IntStream.range(0, 24).mapToObj(i -> search.candidate(ORIGIN, CENTER, i)).toList();
        assertThat(spots.stream().anyMatch(spot -> spot.x() > 0) && spots.stream().anyMatch(spot -> spot.x() < 0)).isTrue();
        assertThat(spots.stream().anyMatch(spot -> spot.z() > 0) && spots.stream().anyMatch(spot -> spot.z() < 0)).isTrue();
    }

    @Test
    void flat_land_with_everything_near_is_a_site_and_scores_well() {
        var verdict = search.judge(probe, CENTER, SPOT, List.of());

        assertThat(verdict.site()).isPresent();
        assertThat(verdict.site().get().center()).isEqualTo(SPOT);
        assertThat(verdict.site().get().landscape()).isEqualTo(Landscape.PLAINS);
        assertThat(verdict.site().get().score()).isGreaterThan(90);
    }

    @Test
    void a_site_midway_scores_higher_than_one_at_the_edge() {
        var near = search.judge(probe, CENTER, new Position(SETTINGS.minDistance(), 64, 0), List.of()).site().orElseThrow();
        var middle = search.judge(probe, CENTER, SPOT, List.of()).site().orElseThrow();

        assertThat(middle.score()).isGreaterThan(near.score());
    }

    @Test
    void water_rivers_and_peaks_in_the_samples_rule_a_site_out() {
        probe.land = (x, z) -> new SiteProbe.Column(64, Landscape.PLAINS, x == 304 && z == 0, false, false);
        assertThat(why(SPOT)).isEqualTo(Rejection.OCEAN);
        probe.land = (x, z) -> new SiteProbe.Column(64, Landscape.PLAINS, false, z == 8, false);
        assertThat(why(SPOT)).isEqualTo(Rejection.RIVER);
        probe.land = (x, z) -> new SiteProbe.Column(64, Landscape.MOUNTAIN, false, false, x == 296);
        assertThat(why(SPOT)).isEqualTo(Rejection.PEAK);
    }

    @Test
    void a_forbidden_landscape_is_out() {
        probe.land = (x, z) -> new SiteProbe.Column(64, Landscape.DESERT, false, false, false);
        assertThat(why(SPOT)).isEqualTo(Rejection.LANDSCAPE);
    }

    @Test
    void steep_and_uneven_land_is_out() {
        probe.land = (x, z) -> new SiteProbe.Column(64 + (x - 300) * 2, Landscape.PLAINS, false, false, false);
        assertThat(why(SPOT)).isEqualTo(Rejection.STEEP);
        // Gentle, but a bump in most samples: nothing steeper than the maximum, yet not flat enough.
        probe.land = (x, z) -> new SiteProbe.Column(64 + (Math.abs(x - 300) >= 4 || Math.abs(z) >= 4 ? 4 : 0),
                Landscape.PLAINS, false, false, false);
        assertThat(why(SPOT)).isEqualTo(Rejection.UNEVEN);
    }

    @Test
    void each_missing_resource_rules_a_site_out() {
        probe.nearby = new SiteProbe.Nearby(false, true, true, true);
        assertThat(why(SPOT)).isEqualTo(Rejection.NO_WATER);
        probe.nearby = new SiteProbe.Nearby(true, false, true, true);
        assertThat(why(SPOT)).isEqualTo(Rejection.NO_WOOD);
        probe.nearby = new SiteProbe.Nearby(true, true, false, true);
        assertThat(why(SPOT)).isEqualTo(Rejection.NO_STONE);
        probe.nearby = new SiteProbe.Nearby(true, true, true, false);
        assertThat(why(SPOT)).isEqualTo(Rejection.NO_SOIL);
    }

    @Test
    void known_and_potential_villages_keep_their_distance() {
        var crowded = search.judge(probe, CENTER, SPOT, List.of(new Position(300 + SETTINGS.site().minVillageDistance() - 1, 64, 0)));
        var fine = search.judge(probe, CENTER, SPOT, List.of(new Position(300 + SETTINGS.site().minVillageDistance(), 64, 0)));

        assertThat(crowded.rejection()).contains(Rejection.CROWDED);
        assertThat(fine.site()).isPresent();
    }

    @Test
    void vanilla_structures_are_never_built_over() {
        probe.structure = true;
        assertThat(why(SPOT)).isEqualTo(Rejection.STRUCTURE);
    }

    @Test
    void the_way_there_must_have_no_ocean_river_or_ravine() {
        assertThat(why(SPOT)).isNull();
        // Sea in the middle of the route, away from the 5x5 grid around the site.
        probe.land = (x, z) -> new SiteProbe.Column(64, Landscape.PLAINS, x >= 90 && x <= 140 && z == 0, false, false);
        assertThat(why(SPOT)).isEqualTo(Rejection.ROUTE);
        // A ravine: the ground drops far below and rises again.
        probe.land = (x, z) -> new SiteProbe.Column(x >= 90 && x <= 140 ? 30 : 64, Landscape.PLAINS, false, false, false);
        assertThat(why(SPOT)).isEqualTo(Rejection.ROUTE);
    }

    @Test
    void judging_only_asks_the_probe_for_columns() {
        search.judge(probe, CENTER, SPOT, List.of());

        assertThat(probe.columnReads).isGreaterThanOrEqualTo(26); // 5x5 samples + the middle, then the route
    }
}
