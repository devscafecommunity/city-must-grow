package com.devscafe.citymustgrow.core.sim;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.economy.Economy;
import com.devscafe.citymustgrow.core.economy.JobDefinition;
import com.devscafe.citymustgrow.core.economy.Yield;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EconomySystemsTest {

    private static final ResourceId FARMER = ResourceId.parse("farmer");
    private static final ResourceId WOODCUTTER = ResourceId.parse("citymustgrow:woodcutter");
    private static final ResourceId BREAD = ResourceId.parse("bread");
    private static final ResourceId LOG = ResourceId.parse("oak_log");

    private static final Economy ECONOMY = new Economy(
            List.of(new JobDefinition(FARMER, 0.5, List.of(new Yield(BREAD, 2.0))),
                    new JobDefinition(WOODCUTTER, 0.5, List.of(new Yield(LOG, 4.0)))),
            new Diet(Map.of(BREAD, 4), 2));

    private static Village village(int population, int homes) {
        var village = Village.found(new VillageId(new UUID(0, 1)),
                VillageSite.at(Position.ORIGIN, Landscape.PLAINS), "Teste", 1L, 0L);
        village.growPopulation(population);
        village.updateHomes(homes);
        return village;
    }

    private static DayContext day() {
        return new DayContext(0, SimRandom.seeded(1));
    }

    @Test
    void allocation_assigns_the_population_to_jobs() {
        var village = village(10, 10);

        new WorkforceAllocation(ECONOMY).simulateDay(village, day());

        assertThat(village.workforce().assignments())
                .containsExactlyInAnyOrderEntriesOf(Map.of(FARMER, 5, WOODCUTTER, 5));
    }

    @Test
    void production_follows_the_workforce() {
        var village = village(10, 10);
        new WorkforceAllocation(ECONOMY).simulateDay(village, day());

        new JobProduction(ECONOMY).simulateDay(village, day());

        assertThat(village.stockpile().amount(BREAD)).isEqualTo(10);
        assertThat(village.stockpile().amount(LOG)).isEqualTo(20);
    }

    @Test
    void physical_deliveries_count_towards_the_day_instead_of_adding_to_it() {
        var village = village(10, 10);
        new WorkforceAllocation(ECONOMY).simulateDay(village, day());
        // 5 woodcutters are expected to bring 20 logs; 15 (of any wood) were physically delivered
        village.workLedger().recordDelivery(WOODCUTTER, 15);

        new JobProduction(ECONOMY).simulateDay(village, day());

        assertThat(village.stockpile().amount(LOG)).isEqualTo(5);
        assertThat(village.stockpile().amount(BREAD)).isEqualTo(10);
        assertThat(village.workLedger().delivered(WOODCUTTER)).isZero();
    }

    @Test
    void delivering_more_than_expected_suppresses_abstract_production_entirely() {
        var village = village(10, 10);
        new WorkforceAllocation(ECONOMY).simulateDay(village, day());
        village.workLedger().recordDelivery(WOODCUTTER, 64);

        new JobProduction(ECONOMY).simulateDay(village, day());

        assertThat(village.stockpile().amount(LOG)).isZero();
    }

    @Test
    void rare_finds_are_found_in_full_even_when_the_work_was_all_done_physically() {
        var emerald = ResourceId.parse("emerald");
        var economy = new Economy(List.of(new JobDefinition(WOODCUTTER, 1, List.of(new Yield(LOG, 4.0)),
                List.of(new Yield(emerald, 0.5)))), new Diet(Map.of(BREAD, 4), 2));
        var village = village(10, 10);
        new WorkforceAllocation(economy).simulateDay(village, day());
        long found = 0;
        for (int day = 0; day < 100; day++) {
            village.workLedger().recordDelivery(WOODCUTTER, 1_000);
            new JobProduction(economy).simulateDay(village, new DayContext(day, SimRandom.seeded(day)));
        }
        found = village.stockpile().amount(emerald);

        // 10 workers × 0.5 a day × 100 days, stochastically rounded day by day.
        assertThat(village.stockpile().amount(LOG)).isZero();
        assertThat(found).isBetween(450L, 550L);
    }

    @Test
    void well_fed_villagers_all_stay() {
        var village = village(10, 10);
        village.stockpile().deposit(BREAD, 5);

        new Feeding(ECONOMY.diet()).simulateDay(village, day());

        assertThat(village.population()).isEqualTo(10);
        assertThat(village.stockpile().amount(BREAD)).isZero();
    }

    @Test
    void hungry_villagers_may_leave() {
        var village = village(40, 40);

        new Feeding(ECONOMY.diet()).simulateDay(village, day());

        assertThat(village.population()).isLessThan(40);
    }

    @Test
    void growth_needs_a_free_home() {
        var crowded = village(6, 6);
        crowded.stockpile().deposit(BREAD, 1_000);
        var growth = new PopulationGrowth(ECONOMY.diet(), 3, 1.0);

        growth.simulateDay(crowded, day());

        assertThat(crowded.population()).isEqualTo(6);
    }

    @Test
    void growth_needs_food_in_reserve_for_the_newcomers_too() {
        var hungry = village(6, 20);
        var growth = new PopulationGrowth(ECONOMY.diet(), 3, 1.0);

        growth.simulateDay(hungry, day());
        hungry.stockpile().deposit(BREAD, 9); // 36 nutrition = 6 villagers * 2/day * 3 days: nothing for a seventh
        growth.simulateDay(hungry, day());
        assertThat(hungry.population()).isEqualTo(6);

        hungry.stockpile().deposit(BREAD, 3); // 48 nutrition: eight mouths for three days
        growth.simulateDay(hungry, day());

        assertThat(hungry.population()).isEqualTo(8);
    }

    @Test
    void every_free_home_may_fill_in_a_day_but_no_more_than_the_village_has_couples() {
        var roomy = village(6, 20);
        var oneBed = village(6, 7);
        var pair = village(2, 20);
        for (var village : java.util.List.of(roomy, oneBed, pair)) {
            village.stockpile().deposit(BREAD, 1_000);
        }
        var growth = new PopulationGrowth(ECONOMY.diet(), 3, 1.0);

        growth.simulateDay(roomy, day());
        growth.simulateDay(oneBed, day());
        growth.simulateDay(pair, day());

        assertThat(roomy.population()).isEqualTo(9); // three couples
        assertThat(oneBed.population()).isEqualTo(7);
        assertThat(pair.population()).isEqualTo(3);
    }

    @Test
    void a_village_of_one_has_no_births_and_chance_decides_how_many_homes_fill() {
        var alone = village(1, 20);
        alone.stockpile().deposit(BREAD, 1_000);
        var never = village(8, 20);
        never.stockpile().deposit(BREAD, 1_000);
        var sometimes = village(40, 80);
        sometimes.stockpile().deposit(BREAD, 10_000);

        new PopulationGrowth(ECONOMY.diet(), 3, 1.0).simulateDay(alone, day());
        new PopulationGrowth(ECONOMY.diet(), 3, 0.0).simulateDay(never, day());
        new PopulationGrowth(ECONOMY.diet(), 3, 0.5).simulateDay(sometimes, day());

        assertThat(alone.population()).isEqualTo(1);
        assertThat(never.population()).isEqualTo(8);
        assertThat(sometimes.population()).isBetween(41, 59); // twenty homes at a coin toss each
    }
}
