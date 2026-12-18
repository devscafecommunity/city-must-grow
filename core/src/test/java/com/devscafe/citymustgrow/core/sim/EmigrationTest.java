package com.devscafe.citymustgrow.core.sim;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.economy.DefaultEconomy;
import com.devscafe.citymustgrow.core.village.Chronicle;
import com.devscafe.citymustgrow.core.village.Decline;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import java.util.List;
import org.junit.jupiter.api.Test;

class EmigrationTest {

    private static final int GRACE = 3;
    /** Everyone leaves on the first hard day past the grace: the outcome does not hang on chance. */
    private static final Decline EVERYONE_LEAVES = new Decline(true, 20, 10, GRACE, 1000);
    private static final Decline NOBODY_LEAVES = new Decline(true, 20, 10, GRACE, 0);

    /** A village of {@code level} with ten people, no food and no bed to spare: prosperity 0. */
    private static Village poor(int level) {
        var village = SimulationFixture.village(7, 10, 0);
        village.updateHomes(10);
        village.setLevel(level);
        return village;
    }

    private static void live(Village village, Decline rules, int days) {
        var emigration = new Emigration(DefaultEconomy.create().diet(), () -> rules);
        for (int day = 0; day < days; day++) {
            emigration.simulateDay(village, new DayContext(day, village.random()));
        }
    }

    private static List<String> log(Village village) {
        return village.life().chronicle().entries().stream().map(Chronicle.Entry::key).toList();
    }

    @Test
    void a_hamlet_expects_nothing_so_it_never_lives_through_hard_times() {
        var village = poor(VillageLevel.HAMLET);

        live(village, EVERYONE_LEAVES, 30);

        assertThat(village.population()).isEqualTo(10);
        assertThat(village.life().fortune().hardDays()).isZero();
        assertThat(log(village)).isEmpty();
    }

    @Test
    void within_the_grace_nobody_leaves_and_nothing_is_written() {
        var village = poor(VillageLevel.TOWN);

        live(village, EVERYONE_LEAVES, GRACE);

        assertThat(village.population()).isEqualTo(10);
        assertThat(village.life().fortune().hardDays()).isEqualTo(GRACE);
        assertThat(log(village)).isEmpty();
    }

    @Test
    void past_the_grace_a_poor_town_loses_its_people_and_the_chronicle_says_when_and_how_many() {
        var village = poor(VillageLevel.TOWN);

        live(village, EVERYONE_LEAVES, GRACE + 1);

        assertThat(village.population()).isZero();
        assertThat(village.life().chronicle().entries()).containsExactly(
                new Chronicle.Entry(GRACE, Emigration.HARD_TIMES_BEGIN, 10),
                new Chronicle.Entry(GRACE, Emigration.LEFT_HARD_TIMES, 10));
    }

    @Test
    void hard_times_begin_once_however_long_they_last() {
        var village = poor(VillageLevel.TOWN);

        live(village, NOBODY_LEAVES, 3 * GRACE);

        assertThat(log(village)).containsExactly(Emigration.HARD_TIMES_BEGIN);
        assertThat(village.life().fortune().hardDays()).isEqualTo(3 * GRACE);
    }

    @Test
    void a_good_day_ends_hard_times_and_the_chronicle_says_so() {
        var village = poor(VillageLevel.TOWN);
        live(village, NOBODY_LEAVES, GRACE + 2);

        village.setLevel(VillageLevel.HAMLET); // a hamlet expects nothing: the next day is not hard
        live(village, NOBODY_LEAVES, 1);

        assertThat(log(village)).containsExactly(Emigration.HARD_TIMES_BEGIN, Emigration.HARD_TIMES_END);
        assertThat(village.life().fortune().hardDays()).isZero();
    }

    @Test
    void a_short_spell_inside_the_grace_ends_with_nothing_written() {
        var village = poor(VillageLevel.TOWN);
        live(village, NOBODY_LEAVES, GRACE);

        village.setLevel(VillageLevel.HAMLET);
        live(village, NOBODY_LEAVES, 1);

        assertThat(log(village)).isEmpty();
    }

    @Test
    void a_city_expects_more_than_a_village() {
        assertThat(Decline.DEFAULT.hardBelow(VillageLevel.HAMLET)).isZero();
        assertThat(Decline.DEFAULT.hardBelow(VillageLevel.VILLAGE)).isEqualTo(10);
        assertThat(Decline.DEFAULT.hardBelow(VillageLevel.CITY)).isEqualTo(40);
        assertThat(Decline.DEFAULT.hard(VillageLevel.CITY, 39)).isTrue();
        assertThat(Decline.DEFAULT.hard(VillageLevel.CITY, 40)).isFalse();
    }

    @Test
    void with_decline_off_nobody_leaves_for_hard_times() {
        var village = poor(VillageLevel.CAPITAL);

        live(village, Decline.OFF, 30);

        assertThat(village.population()).isEqualTo(10);
        assertThat(log(village)).isEmpty();
    }
}
