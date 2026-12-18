package com.devscafe.citymustgrow.core.sim;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.economy.DefaultEconomy;
import com.devscafe.citymustgrow.core.village.Boom;
import com.devscafe.citymustgrow.core.village.Chronicle;
import com.devscafe.citymustgrow.core.village.Life;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import org.junit.jupiter.api.Test;

/** Decision {@code geracao-de-vilas.md} §10: a young village draws settlers beyond its beds. */
class SettlersTest {

    /** Every open place fills: the outcome does not hang on chance. */
    private static final Boom SURE = new Boom(true, 4, VillageLevel.TOWN, 1000, 2, 5);

    /** A village born with its town hall: four people in its four beds, food in store for many more. */
    private static Village born() {
        var village = SimulationFixture.village(3, 4, 2_000);
        village.updateHomes(4);
        return village;
    }

    private static void live(Village village, Boom rules, int days) {
        live(village, rules, 0, days);
    }

    /** Lives the days {@code from} to {@code from + days - 1}; the fixture's villages are founded on day 0. */
    private static void live(Village village, Boom rules, long from, int days) {
        var settlers = new Settlers(new PopulationGrowth(DefaultEconomy.create().diet(), StandardSystems.RESERVE_DAYS, 1.0),
                () -> rules);
        for (long day = from; day < from + days; day++) {
            settlers.simulateDay(village, new DayContext(day, village.random()));
        }
    }

    @Test
    void a_village_with_every_bed_taken_still_draws_settlers_up_to_its_pioneers() {
        var village = born();

        live(village, SURE, 10);

        assertThat(village.population()).isEqualTo(4 + SURE.pioneers());
    }

    @Test
    void no_more_than_the_most_per_day_come_on_one_day_and_the_chronicle_says_how_many() {
        var village = born();

        live(village, SURE, 1);

        assertThat(village.population()).isEqualTo(4 + SURE.mostPerDay());
        assertThat(village.life().chronicle().entries())
                .containsExactly(new Chronicle.Entry(0, Settlers.SETTLERS_ARRIVED, SURE.mostPerDay()));
    }

    @Test
    void new_houses_make_room_for_more() {
        var village = born();
        live(village, SURE, 10);

        village.updateHomes(10);
        live(village, SURE, 10);

        assertThat(village.population()).isEqualTo(10 + SURE.pioneers());
    }

    @Test
    void the_boom_ends_when_the_village_is_a_town() {
        var village = born();
        village.setLevel(VillageLevel.TOWN);

        live(village, SURE, 10);

        assertThat(village.population()).isEqualTo(4);
    }

    @Test
    void nobody_settles_an_empty_village_past_its_truce_or_one_that_is_rationing() {
        var empty = SimulationFixture.village(3, 0, 2_000);
        empty.updateHomes(4);
        var hungry = born();
        for (int day = 0; day < Life.RATIONING_AFTER_DAYS; day++) {
            hungry.life().hungryDay();
        }

        live(empty, SURE, SURE.truceDays(), 10);
        live(hungry, SURE, 10);

        assertThat(empty.population()).isZero();
        assertThat(hungry.population()).isEqualTo(4);
    }

    @Test
    void a_village_that_lost_everyone_in_its_truce_is_settled_again() {
        var emptied = SimulationFixture.village(3, 0, 2_000);
        emptied.updateHomes(4);

        live(emptied, SURE, 1);

        assertThat(emptied.population()).isEqualTo(SURE.mostPerDay());
    }

    @Test
    void the_truce_lasts_its_days_from_the_founding_and_never_for_a_village_of_unknown_age() {
        var founded = java.util.OptionalLong.of(10);

        assertThat(Boom.DEFAULT.inTruce(founded, 10)).isTrue();
        assertThat(Boom.DEFAULT.inTruce(founded, 10 + Boom.DEFAULT.truceDays() - 1)).isTrue();
        assertThat(Boom.DEFAULT.inTruce(founded, 10 + Boom.DEFAULT.truceDays())).isFalse();
        assertThat(Boom.DEFAULT.inTruce(java.util.OptionalLong.empty(), 10)).isFalse();
        assertThat(Boom.OFF.inTruce(founded, 10)).isFalse();
    }

    @Test
    void settlers_come_only_where_the_stock_would_feed_them() {
        var starving = SimulationFixture.village(3, 4, 0);
        starving.updateHomes(4);

        live(starving, SURE, 10);

        assertThat(starving.population()).isEqualTo(4);
    }

    @Test
    void with_the_boom_off_a_village_grows_only_by_births() {
        var village = born();

        live(village, Boom.OFF, 10);

        assertThat(village.population()).isEqualTo(4);
        assertThat(village.life().chronicle().entries()).isEmpty();
    }

    @Test
    void the_open_places_are_the_beds_and_pioneers_left_capped_by_the_day() {
        assertThat(Boom.DEFAULT.openPlaces(VillageLevel.HAMLET, 4, 4)).isEqualTo(2);
        assertThat(Boom.DEFAULT.openPlaces(VillageLevel.VILLAGE, 4, 7)).isEqualTo(1);
        assertThat(Boom.DEFAULT.openPlaces(VillageLevel.VILLAGE, 4, 9)).isZero();
        assertThat(Boom.DEFAULT.openPlaces(VillageLevel.TOWN, 40, 4)).isZero();
    }
}
