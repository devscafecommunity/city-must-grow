package com.devscafe.citymustgrow.core.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class LevelLadderTest {

    private static final LevelRule VILLAGE = LevelRule.of(2, "halls >= 1");
    private static final LevelRule TOWN = LevelRule.of(3, "population >= 8", "farms >= 2", "food_days >= 3");

    private static Metrics metrics(double population, double farms, double foodDays) {
        return Metrics.of(Map.of("halls", 1.0, "population", population, "farms", farms, "food_days", foodDays));
    }

    @Test
    void a_level_is_met_only_when_everything_it_asks_holds() {
        assertThat(TOWN.met(metrics(8, 2, 3))).isTrue();
        assertThat(TOWN.met(metrics(8, 1, 3))).isFalse();
    }

    @Test
    void it_says_what_is_still_missing_in_the_words_it_was_written_in() {
        assertThat(TOWN.missing(metrics(5, 2, 1))).extracting(LevelRule.Requirement::text)
                .containsExactly("population >= 8", "food_days >= 3");
        assertThat(TOWN.missing(metrics(9, 2, 4))).isEmpty();
    }

    @Test
    void the_ladder_gives_the_rule_above_each_level_and_none_at_the_top() {
        var ladder = LevelLadder.of(List.of(TOWN, VILLAGE), name -> true);

        assertThat(ladder.above(1)).contains(VILLAGE);
        assertThat(ladder.above(2)).contains(TOWN);
        assertThat(ladder.above(3)).isEmpty();
        assertThat(ladder.top()).isEqualTo(3);
        assertThat(ladder.rules()).containsExactly(VILLAGE, TOWN);
    }

    @Test
    void with_no_rules_every_village_stays_where_it_starts() {
        assertThat(LevelLadder.none().above(1)).isEmpty();
        assertThat(LevelLadder.none().top()).isEqualTo(1);
    }

    @Test
    void a_level_reading_an_unknown_metric_is_reported_and_left_out_with_those_above_it() {
        var problems = new ArrayList<String>();
        var city = LevelRule.of(4, "population >= 30");

        var ladder = LevelLadder.ofValid(List.of(VILLAGE, TOWN, city), name -> !name.equals("farms"), problems::add);

        assertThat(ladder.rules()).containsExactly(VILLAGE);
        assertThat(problems).containsExactly("level 3 reads unknown metrics: farms",
                "level 4 can never be reached: level 3 is missing");
    }

    @Test
    void a_strict_ladder_refuses_a_gap() {
        assertThatThrownBy(() -> LevelLadder.of(List.of(TOWN), name -> true))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("level 2 is missing");
    }

    @Test
    void no_rule_leads_to_the_level_every_village_starts_at() {
        assertThatThrownBy(() -> LevelRule.of(1, "population >= 1")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void a_level_knows_the_buildings_it_plainly_asks_for() {
        var rule = LevelRule.of(4, "population >= 16", "built.citymustgrow:market >= 1", "buildings.citymustgrow:farm >= 2",
                "built.citymustgrow:farm >= 3", "wall_closed >= 1", "built.citymustgrow:well < 2",
                "built.citymustgrow:house >= 1 or population >= 40");

        assertThat(rule.buildingsAsked()).containsExactly(
                Map.entry(com.devscafe.citymustgrow.api.ResourceId.parse("citymustgrow:farm"), 3),
                Map.entry(com.devscafe.citymustgrow.api.ResourceId.parse("citymustgrow:market"), 1));
    }
}
