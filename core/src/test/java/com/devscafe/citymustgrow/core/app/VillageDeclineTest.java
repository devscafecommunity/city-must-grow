package com.devscafe.citymustgrow.core.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.rules.LevelLadder;
import com.devscafe.citymustgrow.core.rules.LevelRule;
import com.devscafe.citymustgrow.core.village.Chronicle;
import com.devscafe.citymustgrow.core.village.Decline;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.devscafe.citymustgrow.core.village.VillageSnapshot;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Decision {@code historia-das-vilas.md} §4: a village seen short of its level for long enough falls one. */
class VillageDeclineTest {

    private static final ResourceId BREAD = ResourceId.parse("bread");
    private static final Diet DIET = new Diet(Map.of(BREAD, 4), 2);
    private static final LevelLadder LADDER = LevelLadder.of(List.of(
            LevelRule.of(2, "built.citymustgrow:town_hall >= 1"),
            LevelRule.of(3, "population >= 8")), VillageProgress::isKnown);
    private static final int FALL_AFTER = 3;
    private static final Decline RULES = new Decline(true, FALL_AFTER, 10, 7, 20);

    private final Village village = Village.found(new VillageId(new UUID(0, 9)),
            VillageSite.at(Position.ORIGIN, Landscape.PLAINS), "Ruína Teste", 1L, 0L);

    /** A town: its hall stands and eight people live in it. */
    private void becomeATown() {
        village.plan().add(new Lot(VillageLevel.TOWN_HALL, Position.ORIGIN, 9, 9));
        village.growPopulation(8);
        assertThat(VillageProgress.advance(village, LADDER, DIET, VillageProgress.NOTHING_SEEN)).hasValue(VillageLevel.TOWN);
    }

    /** Looks at the village once on each of the next {@code days} days; the last level it fell to. */
    private OptionalInt liveDays(int days, Decline rules) {
        var fell = OptionalInt.empty();
        for (int day = 0; day < days; day++) {
            village.markSimulatedUntil(village.simulatedUntil() + GameTime.TICKS_PER_DAY);
            var today = VillageProgress.decline(village, LADDER, DIET, VillageProgress.NOTHING_SEEN, rules);
            fell = today.isPresent() ? today : fell;
        }
        return fell;
    }

    @Test
    void a_town_short_of_its_people_for_the_days_falls_to_a_village_and_keeps_its_peak() {
        becomeATown();
        village.shrinkPopulation(4);

        assertThat(liveDays(FALL_AFTER - 1, RULES)).isEmpty();
        assertThat(village.level()).isEqualTo(VillageLevel.TOWN);
        assertThat(liveDays(1, RULES)).hasValue(VillageLevel.VILLAGE);

        assertThat(village.level()).isEqualTo(VillageLevel.VILLAGE);
        assertThat(village.peakLevel()).isEqualTo(VillageLevel.TOWN);
        assertThat(VillageLevel.peak(village)).isEqualTo(VillageLevel.TOWN);
        assertThat(village.life().chronicle().entries()).last()
                .isEqualTo(new Chronicle.Entry(village.day(), VillageProgress.LEVEL_DOWN, VillageLevel.VILLAGE));
    }

    @Test
    void a_village_says_what_its_own_level_asks_and_it_does_not_show() {
        assertThat(VillageProgress.shortOf(village, LADDER, DIET, VillageProgress.NOTHING_SEEN))
                .as("a hamlet has no level to hold").isEmpty();
        becomeATown();
        assertThat(VillageProgress.shortOf(village, LADDER, DIET, VillageProgress.NOTHING_SEEN))
                .as("a town with its eight people").isEmpty();

        village.shrinkPopulation(4);

        assertThat(VillageProgress.shortOf(village, LADDER, DIET, VillageProgress.NOTHING_SEEN))
                .extracting(LevelRule.Requirement::text).containsExactly("population >= 8");
        assertThat(VillageProgress.missing(village, LADDER, DIET, VillageProgress.NOTHING_SEEN))
                .as("the top of this ladder: nothing higher to lack").isEmpty();
    }

    @Test
    void each_day_counts_once_however_often_the_village_is_looked_at() {
        becomeATown();
        village.shrinkPopulation(4);

        for (int look = 0; look < 10 * FALL_AFTER; look++) {
            VillageProgress.decline(village, LADDER, DIET, VillageProgress.NOTHING_SEEN, RULES);
        }

        assertThat(village.level()).isEqualTo(VillageLevel.TOWN);
        assertThat(village.life().fortune().shortDays()).isEqualTo(1);
    }

    @Test
    void a_day_that_meets_the_level_starts_the_count_again() {
        becomeATown();
        village.shrinkPopulation(4);
        liveDays(FALL_AFTER - 1, RULES);

        village.growPopulation(4);
        liveDays(1, RULES);
        village.shrinkPopulation(4);

        assertThat(liveDays(FALL_AFTER - 1, RULES)).isEmpty();
        assertThat(village.level()).isEqualTo(VillageLevel.TOWN);
    }

    @Test
    void once_fallen_it_takes_as_many_days_again_to_fall_further() {
        becomeATown();
        village.shrinkPopulation(4);
        liveDays(FALL_AFTER, RULES);
        village.plan().remove(village.plan().lots().getFirst());

        assertThat(liveDays(FALL_AFTER - 1, RULES)).isEmpty();
        assertThat(liveDays(1, RULES)).hasValue(VillageLevel.HAMLET);
        assertThat(liveDays(5 * FALL_AFTER, RULES)).as("a hamlet has nothing to fall from").isEmpty();
        assertThat(village.peakLevel()).isEqualTo(VillageLevel.TOWN);
    }

    @Test
    void a_fallen_village_rises_again_when_it_earns_the_level_back() {
        becomeATown();
        village.shrinkPopulation(4);
        liveDays(FALL_AFTER, RULES);

        village.growPopulation(4);

        assertThat(VillageProgress.advance(village, LADDER, DIET, VillageProgress.NOTHING_SEEN)).hasValue(VillageLevel.TOWN);
        assertThat(village.life().chronicle().entries().stream().map(Chronicle.Entry::key))
                .containsSubsequence(VillageProgress.LEVEL_UP, VillageProgress.LEVEL_DOWN, VillageProgress.LEVEL_UP);
    }

    @Test
    void with_decline_off_a_level_is_kept_and_no_day_counts() {
        becomeATown();
        village.shrinkPopulation(4);

        assertThat(liveDays(10 * FALL_AFTER, Decline.OFF)).isEmpty();

        assertThat(village.level()).isEqualTo(VillageLevel.TOWN);
        assertThat(village.life().fortune().shortDays()).isZero();
    }

    @Test
    void the_peak_and_the_days_short_survive_a_restore() {
        becomeATown();
        village.shrinkPopulation(4);
        liveDays(FALL_AFTER + 1, RULES);

        VillageSnapshot saved = village.snapshot();
        var restored = Village.restore(saved);

        assertThat(restored.level()).isEqualTo(VillageLevel.VILLAGE);
        assertThat(restored.peakLevel()).isEqualTo(VillageLevel.TOWN);
        assertThat(restored.life().fortune().shortDays()).isEqualTo(village.life().fortune().shortDays());
        assertThat(restored.life().fortune().founded()).hasValue(0);
        assertThat(restored.snapshot()).isEqualTo(saved);
    }

    @Test
    void a_village_saved_before_it_had_a_peak_peaks_at_its_level() {
        becomeATown();
        var saved = village.snapshot();
        var old = new VillageSnapshot(saved.id(), saved.name(), saved.site(), saved.population(), saved.homes(),
                saved.stock(), saved.workforce(), saved.jobModifiers(), saved.rulesLastFired(), saved.workDelivered(),
                saved.storehouse(), saved.lots(), saved.construction(),
                new com.devscafe.citymustgrow.core.village.Life.State(0, 0, List.of()), saved.randomState(),
                saved.simulatedUntil(), saved.level(), saved.census());

        assertThat(Village.restore(old).peakLevel()).isEqualTo(VillageLevel.TOWN);
        assertThat(Village.restore(old).life().fortune().founded()).as("founded long ago, as far as anyone knows").isEmpty();
    }
}
