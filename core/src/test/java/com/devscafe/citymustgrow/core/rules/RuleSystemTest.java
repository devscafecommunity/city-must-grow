package com.devscafe.citymustgrow.core.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.economy.DefaultEconomy;
import com.devscafe.citymustgrow.core.economy.Economy;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.sim.DayContext;
import com.devscafe.citymustgrow.core.sim.RuleSystem;
import com.devscafe.citymustgrow.core.sim.WorkforceAllocation;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RuleSystemTest {

    private static final Economy ECONOMY = DefaultEconomy.create();
    private static final ResourceId FARMER = DefaultEconomy.FARMER;

    private static Village village() {
        var village = Village.found(new VillageId(new UUID(0, 1)),
                VillageSite.at(Position.ORIGIN, Landscape.PLAINS), "A", 1L, 0L);
        village.growPopulation(10);
        village.updateHomes(10);
        return village;
    }

    private static Rule famine(int cooldownDays) {
        return new Rule(ResourceId.parse("test:famine"), RuleParser.condition("food_days < 2"),
                List.of(new AdjustJobWeight(FARMER, 3.0, 2)), 0, cooldownDays);
    }

    private static DayContext day(long day) {
        return new DayContext(day, SimRandom.seeded(day));
    }

    private static RuleSystem system(Rule... rules) {
        return new RuleSystem(RuleBook.of(List.of(rules), VillageMetrics::isKnown), ECONOMY.diet());
    }

    @Test
    void a_matching_rule_boosts_a_job_for_its_duration() {
        var village = village();

        system(famine(0)).simulateDay(village, day(5));

        assertThat(village.policies().jobWeightFactor(FARMER, 5)).isEqualTo(3.0);
        assertThat(village.policies().jobWeightFactor(FARMER, 6)).isEqualTo(3.0);
        assertThat(village.policies().jobWeightFactor(FARMER, 7)).isEqualTo(1.0);
    }

    @Test
    void boosted_weights_change_the_allocation() {
        var village = village();
        system(famine(0)).simulateDay(village, day(0));

        new WorkforceAllocation(ECONOMY).simulateDay(village, day(0));

        // weights 1.5 : 0.3 : 0.2 -> quotas 7.5 / 1.5 / 1.0; the spare worker breaks the
        // 0.5 tie by id (citymustgrow:woodcutter < minecraft:farmer). Without the rule: 5.
        assertThat(village.workforce().workers(FARMER)).isEqualTo(7);
    }

    @Test
    void a_rule_that_does_not_match_does_nothing() {
        var village = village();
        village.stockpile().deposit(ResourceId.parse("bread"), 100);

        system(famine(0)).simulateDay(village, day(0));

        assertThat(village.policies().jobWeightFactor(FARMER, 0)).isEqualTo(1.0);
    }

    @Test
    void cooldown_prevents_refiring_until_it_expires() {
        var village = village();
        var rules = system(famine(5));

        rules.simulateDay(village, day(0));
        rules.simulateDay(village, day(3));
        assertThat(village.policies().jobWeightFactor(FARMER, 3)).isEqualTo(1.0);

        rules.simulateDay(village, day(5));
        assertThat(village.policies().jobWeightFactor(FARMER, 5)).isEqualTo(3.0);
    }

    @Test
    void higher_priority_rules_apply_last_and_win() {
        var village = village();
        var low = new Rule(ResourceId.parse("test:a_low"), RuleParser.condition("population > 0"),
                List.of(new AdjustJobWeight(FARMER, 2.0, 1)), 1, 0);
        var high = new Rule(ResourceId.parse("test:z_high"), RuleParser.condition("population > 0"),
                List.of(new AdjustJobWeight(FARMER, 0.5, 1)), 10, 0);

        system(high, low).simulateDay(village, day(0));

        assertThat(village.policies().jobWeightFactor(FARMER, 0)).isEqualTo(0.5);
    }

    @Test
    void rules_reading_unknown_metrics_are_rejected_when_the_book_is_built() {
        var broken = new Rule(ResourceId.parse("test:broken"), RuleParser.condition("happiness < 3"),
                List.of(), 0, 0);

        assertThatThrownBy(() -> system(broken))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("test:broken")
                .hasMessageContaining("happiness");
    }

    @Test
    void the_default_rule_book_is_valid_and_reacts_to_famine() {
        var village = village();
        var rules = new RuleSystem(DefaultRules.book(), ECONOMY.diet());

        rules.simulateDay(village, day(0));

        assertThat(village.policies().jobWeightFactor(FARMER, 0)).isGreaterThan(1.0);
    }

    @Test
    void a_rule_cannot_undo_an_active_modifier_of_another_in_the_opposite_direction() {
        var village = village();
        var cut = new Rule(ResourceId.parse("test:b_cut"), RuleParser.condition("population > 0"),
                List.of(new AdjustJobWeight(FARMER, 0.5, 3)), 0, 0);
        village.policies().setJobModifier(FARMER, 2.0, 3);

        system(cut).simulateDay(village, day(1));

        assertThat(village.policies().jobWeightFactor(FARMER, 1)).isEqualTo(2.0);
        system(cut).simulateDay(village, day(3));
        assertThat(village.policies().jobWeightFactor(FARMER, 3)).isEqualTo(0.5);
    }

    @Test
    void two_opposed_rules_flip_a_job_at_most_once_per_modifier_duration() {
        var village = village();
        var boost = new Rule(ResourceId.parse("test:a_boost"), RuleParser.condition("population > 0"),
                List.of(new AdjustJobWeight(FARMER, 2.0, 3)), 0, 0);
        var cut = new Rule(ResourceId.parse("test:b_cut"), RuleParser.condition("population > 0"),
                List.of(new AdjustJobWeight(FARMER, 0.5, 3)), 0, 0);
        var rules = system(boost, cut);
        int flips = 0;
        double last = 1.0;
        for (long day = 0; day < 30; day++) {
            rules.simulateDay(village, day(day));
            double now = village.policies().jobWeightFactor(FARMER, day);
            if ((now - 1) * (last - 1) < 0) {
                flips++;
            }
            last = now;
        }

        assertThat(flips).isLessThanOrEqualTo(30 / 3);
    }
}
