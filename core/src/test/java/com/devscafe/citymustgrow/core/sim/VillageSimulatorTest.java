package com.devscafe.citymustgrow.core.sim;

import static com.devscafe.citymustgrow.core.sim.SimulationFixture.DAY;
import static com.devscafe.citymustgrow.core.sim.SimulationFixture.FOOD;
import static com.devscafe.citymustgrow.core.sim.SimulationFixture.simulator;
import static com.devscafe.citymustgrow.core.sim.SimulationFixture.village;
import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.craft.CraftingContext;
import com.devscafe.citymustgrow.core.craft.Crafts;
import com.devscafe.citymustgrow.core.economy.DefaultEconomy;
import com.devscafe.citymustgrow.core.economy.Economy;
import com.devscafe.citymustgrow.core.economy.JobDefinition;
import com.devscafe.citymustgrow.core.rules.DefaultRules;
import com.devscafe.citymustgrow.core.rules.RuleBook;
import com.devscafe.citymustgrow.core.village.Boom;
import com.devscafe.citymustgrow.core.village.Decline;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.ArrayList;
import java.util.List;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.Size;
import org.junit.jupiter.api.Test;

class VillageSimulatorTest {

    @Test
    void same_seed_same_history() {
        var a = village(42, 10, 200);
        var b = village(42, 10, 200);

        simulator().advanceTo(a, 100 * DAY);
        simulator().advanceTo(b, 100 * DAY);

        assertThat(a.snapshot()).isEqualTo(b.snapshot());
    }

    @Test
    void different_world_seeds_diverge() {
        var a = village(1, 10, 200);
        var b = village(2, 10, 200);

        simulator().advanceTo(a, 100 * DAY);
        simulator().advanceTo(b, 100 * DAY);

        assertThat(a.snapshot()).isNotEqualTo(b.snapshot());
    }

    @Property(tries = 50)
    void offline_catch_up_in_one_jump_equals_any_sequence_of_partial_updates(
            @ForAll @Size(max = 12) List<@IntRange(min = 0, max = 60_000) Integer> steps) {
        var stepped = village(7, 10, 100);
        var jumped = village(7, 10, 100);
        var simulator = simulator();

        long now = 0;
        for (int step : steps) {
            now += step;
            simulator.advanceTo(stepped, now);
        }
        simulator.advanceTo(jumped, now);

        assertThat(stepped.snapshot()).isEqualTo(jumped.snapshot());
    }

    @Test
    void partial_days_are_kept_for_the_next_update() {
        var village = village(3, 5, 50);
        var simulator = simulator();

        assertThat(simulator.advanceTo(village, DAY + DAY / 2)).isEqualTo(1);
        assertThat(simulator.advanceTo(village, 2 * DAY)).isEqualTo(1);
        assertThat(village.simulatedUntil()).isEqualTo(2 * DAY);
    }

    @Test
    void time_going_backwards_simulates_nothing() {
        var village = village(3, 5, 50);
        var simulator = simulator();
        simulator.advanceTo(village, 5 * DAY);

        assertThat(simulator.advanceTo(village, 2 * DAY)).isZero();
        assertThat(village.simulatedUntil()).isEqualTo(5 * DAY);
    }

    @Test
    void catch_up_is_capped_and_skips_the_excess() {
        var village = village(3, 5, 50);

        int simulated = SimulationFixture.simulator(30).advanceTo(village, 1_000 * DAY);

        assertThat(simulated).isEqualTo(30);
        assertThat(village.simulatedUntil()).isEqualTo(1_000 * DAY);
    }

    @Test
    void systems_run_in_declared_order_every_day() {
        var calls = new ArrayList<String>();
        SimulationSystem first = (v, ctx) -> calls.add("first@" + ctx.day());
        SimulationSystem second = (v, ctx) -> calls.add("second@" + ctx.day());

        new VillageSimulator(List.of(first, second), 100).advanceTo(village(1, 1, 0), 2 * DAY);

        assertThat(calls).containsExactly("first@0", "second@0", "first@1", "second@1");
    }

    @Test
    void well_fed_village_grows_up_to_its_housing_and_the_settlers_camping_beyond_it() {
        var village = village(42, 10, 500);

        simulator().advanceTo(village, 60 * DAY);

        assertThat(village.population()).isGreaterThan(10).isLessThanOrEqualTo(SimulationFixture.HOMES + Boom.DEFAULT.pioneers());
        assertThat(village.stockpile().amount(FOOD)).isPositive();
    }

    /**
     * Playtest 2026-12-17: a village born with its town hall, four people in its four beds, stayed
     * so: no bed free, nobody born. The founding boom brings settlers beyond the beds, the hands
     * its first houses need; with the boom off it is as stuck as it was.
     */
    @Test
    void a_village_born_with_every_bed_taken_draws_settlers_and_only_the_boom_unsticks_it() {
        var booming = village(42, 4, 200);
        booming.updateHomes(4);
        var stuck = village(42, 4, 200);
        stuck.updateHomes(4);
        var without = new VillageSimulator(StandardSystems.of(DefaultEconomy.create(), DefaultRules.book(), Crafts.NONE,
                new CraftingContext(), new Tuning(() -> Decline.DEFAULT, () -> Boom.OFF)), 10_000);

        simulator().advanceTo(booming, 5 * DAY);
        without.advanceTo(stuck, 5 * DAY);

        assertThat(booming.population()).isGreaterThan(4).isLessThanOrEqualTo(4 + Boom.DEFAULT.pioneers());
        assertThat(stuck.population()).isEqualTo(4);
    }

    @Test
    void a_fresh_village_feeds_itself_and_gathers_materials() {
        var village = village(42, 7, 0);

        simulator().advanceTo(village, 100 * DAY);

        assertThat(village.population()).isBetween(7, SimulationFixture.HOMES + Boom.DEFAULT.pioneers());
        assertThat(village.workforce().total()).isEqualTo(village.population());
        assertThat(village.stockpile().amount(ResourceId.parse("oak_log"))).isGreaterThan(100);
        assertThat(village.stockpile().amount(ResourceId.parse("cobblestone"))).isGreaterThan(100);
    }

    @Test
    void rules_help_a_starving_village_recover() {
        // An economy that under-staffs farms: 3 farmers out of 20 cannot feed the village.
        var defaults = DefaultEconomy.create();
        var poorlyPlanned = new Economy(defaults.jobs().stream()
                .map(job -> job.job().equals(DefaultEconomy.FARMER)
                        ? new JobDefinition(job.job(), 0.1, job.yields()) : job)
                .toList(), defaults.diet());
        var withRules = village(42, 20, 0);
        var withoutRules = village(42, 20, 0);

        new VillageSimulator(StandardSystems.of(poorlyPlanned, DefaultRules.book()), 10_000)
                .advanceTo(withRules, 15 * DAY);
        new VillageSimulator(StandardSystems.of(poorlyPlanned, RuleBook.empty()), 10_000)
                .advanceTo(withoutRules, 15 * DAY);

        assertThat(withoutRules.population()).isLessThan(20);
        assertThat(withRules.population()).isGreaterThanOrEqualTo(20);
    }

    @Test
    void starving_village_shrinks_but_never_below_zero() {
        Village village = village(42, 10, 0);
        var diet = DefaultEconomy.create().diet();
        var noProduction = new VillageSimulator(List.of(
                new Feeding(diet), new PopulationGrowth(diet, 3, 0.2)), 1_000);

        noProduction.advanceTo(village, 60 * DAY);

        assertThat(village.population()).isLessThan(10).isGreaterThanOrEqualTo(0);
    }
}
