package com.devscafe.citymustgrow.common.worldgen;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.planning.Terrain;
import com.devscafe.citymustgrow.core.village.SiteSurvey;
import java.util.ArrayList;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntBinaryOperator;
import org.junit.jupiter.api.Test;

/** The two-stage survey of a village's site, on lands made up for the test (no generator, no game). */
class VillageSitesTest {

    private static final int SEA = 63;
    /** The top of a column under water. */
    private static final int SEABED = 45;
    private static final int MID_X = 1_000;
    private static final int MID_Z = -2_000;

    /** A land whose real top is {@code tops}; the sketch reads it {@code low} blocks low; villages' biomes where {@code biome} says. */
    private static final class Land implements VillageSites.Reader {

        private final IntBinaryOperator tops;
        private final int low;
        private final IntBinaryOperator biome;
        private final AtomicInteger sketches = new AtomicInteger();
        private final AtomicInteger probes = new AtomicInteger();

        Land(IntBinaryOperator tops, int low, IntBinaryOperator biome) {
            this.tops = tops;
            this.low = low;
            this.biome = biome;
        }

        Land(IntBinaryOperator tops) {
            this(tops, 0, (x, z) -> 1);
        }

        @Override
        public int sketch(int x, int z) {
            sketches.incrementAndGet();
            return tops.applyAsInt(x - MID_X, z - MID_Z) - low;
        }

        @Override
        public Terrain.Column probe(int x, int z) {
            probes.incrementAndGet();
            int top = tops.applyAsInt(x - MID_X, z - MID_Z);
            return new Terrain.Column(top, top < SEA - 1 ? Terrain.Surface.WATER : Terrain.Surface.BUILDABLE);
        }

        @Override
        public boolean takes(int x, int y, int z) {
            return biome.applyAsInt(x - MID_X, z - MID_Z) > 0;
        }

        @Override
        public int seaLevel() {
            return SEA;
        }
    }

    @Test
    void on_open_flat_land_the_village_stands_where_the_game_starts_it_and_one_place_is_confirmed() {
        var land = new Land((dx, dz) -> 70);
        var survey = VillageSites.survey(MID_X, MID_Z, land);

        assertThat(survey.site()).contains(new VillageSites.Site(MID_X, 70, MID_Z, 1));
        assertThat(survey.refusal()).isEqualTo(SiteSurvey.Refusal.NONE);
        assertThat(land.probes.get()).isEqualTo(VillageSites.SEAT_POINTS);
        assertThat(survey.columns()).isEqualTo(land.sketches.get() + land.probes.get());
    }

    @Test
    void a_start_whose_middle_is_in_a_lake_moves_to_the_land_beside_it_instead_of_vanishing() {
        // A lake 20 blocks round the middle of the chunk, in a plain.
        var land = new Land((dx, dz) -> dx * dx + dz * dz <= 20 * 20 ? SEABED : 70);

        assertThat(VillageSites.seat(land, MID_X, MID_Z).refusal()).isEqualTo(SiteSurvey.Refusal.WATER);
        var site = VillageSites.survey(MID_X, MID_Z, land).site().orElseThrow();
        assertThat(Math.abs(site.x() - MID_X)).isBetween(1, VillageSites.MOST_OFFSET);
        assertThat(Math.abs(site.z() - MID_Z)).isLessThanOrEqualTo(VillageSites.MOST_OFFSET);
        assertThat(site.floor()).isEqualTo(70);
        assertThat(VillageSites.seat(land, site.x(), site.z()).refusal()).isEqualTo(SiteSurvey.Refusal.NONE);
    }

    @Test
    void a_start_on_a_cliff_moves_to_the_flat_land_beside_it() {
        // West of the middle the land climbs a block every block; east of x = 8 it is flat.
        var land = new Land((dx, dz) -> dx < 8 ? 70 + (8 - dx) : 70);

        assertThat(VillageSites.seat(land, MID_X, MID_Z).refusal()).isEqualTo(SiteSurvey.Refusal.STEEP);
        var site = VillageSites.survey(MID_X, MID_Z, land).site().orElseThrow();
        assertThat(site.x() - MID_X).isBetween(16, VillageSites.MOST_OFFSET);
        assertThat(site.floor()).isEqualTo(70);
    }

    @Test
    void open_sea_has_no_village_and_costs_no_probe() {
        var land = new Land((dx, dz) -> SEABED);
        var survey = VillageSites.survey(MID_X, MID_Z, land);

        assertThat(survey.site()).isEmpty();
        assertThat(survey.biome()).isTrue();
        assertThat(survey.refusal()).isEqualTo(SiteSurvey.Refusal.WATER);
        assertThat(land.probes.get()).isZero();
    }

    @Test
    void a_start_in_a_biome_that_takes_no_village_has_none_and_reads_no_land_at_all() {
        var land = new Land((dx, dz) -> 70, 0, (dx, dz) -> 0);
        var survey = VillageSites.survey(MID_X, MID_Z, land);

        assertThat(survey.site()).isEmpty();
        assertThat(survey.biome()).isFalse();
        assertThat(survey.refusal()).isEqualTo(SiteSurvey.Refusal.BIOME);
        assertThat(survey.columns()).isZero();
        assertThat(land.sketches.get() + land.probes.get()).isZero();
    }

    @Test
    void the_site_stands_in_a_villages_biome_even_when_better_land_lies_in_another() {
        // Villages' biome only west of x = 8; the land is the same everywhere.
        var land = new Land((dx, dz) -> 70, 0, (dx, dz) -> dx < 8 ? 1 : 0);
        var site = VillageSites.survey(MID_X, MID_Z, land).site().orElseThrow();

        assertThat(site.x() - MID_X).isLessThan(8);
    }

    @Test
    void the_sketch_only_ranks_land_it_reads_a_little_under_the_sea_is_still_confirmed() {
        // Low land two blocks above the sea, which the sketch reads five blocks low: under the sea.
        var land = new Land((dx, dz) -> SEA + 2, 5, (dx, dz) -> 1);

        assertThat(VillageSites.survey(MID_X, MID_Z, land).site()).contains(new VillageSites.Site(MID_X, SEA + 2, MID_Z, 1));
    }

    @Test
    void land_the_sketch_promises_where_the_probe_finds_water_is_refused_within_the_tries_allowed() {
        // The sketch reads the seabed 30 blocks high: land everywhere, and none is real.
        var land = new Land((dx, dz) -> SEABED, -30, (dx, dz) -> 1);
        var survey = VillageSites.survey(MID_X, MID_Z, land);

        assertThat(survey.site()).isEmpty();
        assertThat(survey.refusal()).isEqualTo(SiteSurvey.Refusal.WATER);
        assertThat(land.probes.get()).isEqualTo(VillageSites.MOST_TRIES * VillageSites.SEAT_POINTS);
    }

    @Test
    void the_same_land_gives_the_same_site_from_any_thread() throws Exception {
        IntBinaryOperator tops = (dx, dz) -> Math.floorMod(dx * 7 + dz * 13, 97) < 30 ? SEABED : 66 + Math.floorMod(dx / 24 + dz / 40, 4);
        var expected = VillageSites.survey(MID_X, MID_Z, new Land(tops));
        var asked = new ArrayList<Callable<VillageSites.Survey>>();
        for (int i = 0; i < 32; i++) {
            asked.add(() -> VillageSites.survey(MID_X, MID_Z, new Land(tops)));
        }
        try (var threads = Executors.newFixedThreadPool(8)) {
            for (var answer : threads.invokeAll(asked)) {
                assertThat(answer.get()).isEqualTo(expected);
            }
        }
    }
}
