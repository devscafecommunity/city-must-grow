package com.devscafe.citymustgrow.core.sim;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.trade.Market;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

/** The treasury over the long run (R4.7): no endless growth from trade, no village broke for good. */
class TreasuryTest {

    private static final ResourceId EMERALD = Market.CURRENCY;
    private final Treasury treasury = new Treasury();

    private Village village(int population) {
        return SimulationFixture.village(42L, population, 0);
    }

    private void day(Village village, long day) {
        treasury.simulateDay(village, new DayContext(day, SimRandom.seeded(day)));
    }

    @Test
    void fractions_add_up_over_the_days_without_any_draw() {
        assertThat(LongStream.range(0, 10).map(day -> Treasury.share(0.7, day)).sum()).isEqualTo(7);
        assertThat(LongStream.range(0, 20).map(day -> Treasury.share(0.05, day)).sum()).isEqualTo(1);
        assertThat(Treasury.share(0, 3)).isZero();
    }

    @Test
    void a_broke_village_earns_its_way_back() {
        var village = village(10);
        for (long day = 0; day < 30; day++) {
            day(village, day);
        }

        assertThat(village.stockpile().amount(EMERALD)).isEqualTo(30);
    }

    @Test
    void upkeep_never_takes_more_than_the_treasury_has() {
        var village = village(0);
        for (int i = 0; i < 40; i++) {
            village.plan().add(new com.devscafe.citymustgrow.core.village.Lot(ResourceId.parse("citymustgrow:house"),
                    new com.devscafe.citymustgrow.core.village.Position(i * 10, 64, 0), 5, 5));
        }
        village.stockpile().deposit(EMERALD, 3);
        for (long day = 0; day < 10; day++) {
            day(village, day); // two emeralds of upkeep a day
        }

        assertThat(village.stockpile().amount(EMERALD)).isZero();
    }

    @Test
    void trade_surpluses_stop_at_a_ceiling_instead_of_growing_without_end() {
        var village = village(10);
        long inflow = 50; // players buy a lot from it every day
        long highest = 0;
        for (long day = 0; day < 2_000; day++) {
            village.stockpile().deposit(EMERALD, inflow);
            day(village, day);
            highest = Math.max(highest, village.stockpile().amount(EMERALD));
        }

        long ceiling = Treasury.ceiling(10);
        // Spending 10% of the excess a day balances 50 a day at about 500 above the ceiling.
        assertThat(highest).isLessThan(ceiling + 10 * inflow + inflow);
        assertThat(village.stockpile().amount(EMERALD)).isGreaterThan(ceiling);
    }

    @Test
    void over_two_thousand_days_of_random_trade_the_treasury_stays_within_bounds_and_never_stays_empty() {
        var village = village(12);
        var random = SimRandom.seeded(7);
        long ceiling = Treasury.ceiling(12);
        int emptyRun = 0;
        int longestEmptyRun = 0;
        for (long day = 0; day < 2_000; day++) {
            long held = village.stockpile().amount(EMERALD);
            // Some days players buy (emeralds in), some days they sell everything the village can pay.
            if (random.chance(0.5)) {
                village.stockpile().deposit(EMERALD, random.nextInt(80));
            } else {
                village.stockpile().withdrawUpTo(EMERALD, random.nextInt((int) Math.max(1, held + 1)));
            }
            day(village, day);
            long now = village.stockpile().amount(EMERALD);
            assertThat(now).isBetween(0L, ceiling + 10 * 80L);
            emptyRun = now == 0 ? emptyRun + 1 : 0;
            longestEmptyRun = Math.max(longestEmptyRun, emptyRun);
        }

        assertThat(longestEmptyRun).isZero();
    }

    @Test
    void the_full_daily_pipeline_keeps_a_village_solvent_for_years() {
        var village = SimulationFixture.village(42L, 8, 400);
        var simulator = SimulationFixture.simulator();

        simulator.advanceTo(village, 1_000 * SimulationFixture.DAY);

        assertThat(village.stockpile().amount(EMERALD))
                .isPositive()
                .isLessThanOrEqualTo(Treasury.ceiling(village.population()) + 64);
    }
}
