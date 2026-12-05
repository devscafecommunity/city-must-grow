package com.devscafe.citymustgrow.core.sim;

import static com.devscafe.citymustgrow.core.sim.SimulationFixture.DAY;
import static com.devscafe.citymustgrow.core.sim.SimulationFixture.FOOD;
import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.economy.DefaultEconomy;
import com.devscafe.citymustgrow.core.village.Life;
import java.util.List;
import org.junit.jupiter.api.Test;

class ScarcityTest {


    private static List<String> log(com.devscafe.citymustgrow.core.village.Village village) {
        return village.life().chronicle().entries().stream().map(entry -> entry.key()).toList();
    }

    @Test
    void days_without_enough_food_start_rationing_and_the_log_says_so_once() {
        var village = SimulationFixture.village(5, 10, 0);
        var feeding = new Feeding(DefaultEconomy.create().diet());
        var random = village.random();

        for (int day = 0; day < 6; day++) {
            feeding.simulateDay(village, new DayContext(day, random));
        }

        assertThat(village.life().rationing()).isTrue();
        assertThat(log(village).stream().filter(Feeding.RATIONING_BEGINS::equals)).hasSize(1);
        assertThat(log(village)).contains(Feeding.LEFT_HUNGRY);
        assertThat(village.population()).isLessThan(10);
    }

    @Test
    void a_rationing_village_has_no_births_even_with_stock_and_beds() {
        var village = SimulationFixture.village(5, 4, 0);
        for (int i = 0; i < Life.RATIONING_AFTER_DAYS; i++) {
            village.life().hungryDay();
        }
        village.stockpile().deposit(FOOD, 1_000);
        var growth = new PopulationGrowth(DefaultEconomy.create().diet(), 3, 1.0);

        growth.simulateDay(village, new DayContext(0, village.random()));

        assertThat(village.population()).isEqualTo(4);
    }

    @Test
    void food_again_ends_the_rationing_and_the_log_says_so() {
        var village = SimulationFixture.village(5, 4, 0);
        var feeding = new Feeding(DefaultEconomy.create().diet());
        for (int day = 0; day < Life.RATIONING_AFTER_DAYS; day++) {
            feeding.simulateDay(village, new DayContext(day, village.random()));
        }
        assertThat(village.life().rationing()).isTrue();
        village.stockpile().deposit(FOOD, 1_000);

        feeding.simulateDay(village, new DayContext(10, village.random()));

        assertThat(village.life().rationing()).isFalse();
        assertThat(log(village)).contains(Feeding.RATIONING_ENDS);
    }

    @Test
    void an_empty_village_counts_its_days_and_people_coming_back_reset_them() {
        var village = SimulationFixture.village(5, 0, 0);
        var simulator = SimulationFixture.simulator();

        simulator.advanceTo(village, 5 * DAY);
        assertThat(village.life().emptyDays()).isEqualTo(5);
        assertThat(log(village).stream().filter(Emptiness.EMPTIED::equals)).hasSize(1);

        village.growPopulation(2);
        simulator.advanceTo(village, 6 * DAY);
        assertThat(village.life().emptyDays()).isZero();
    }
}
