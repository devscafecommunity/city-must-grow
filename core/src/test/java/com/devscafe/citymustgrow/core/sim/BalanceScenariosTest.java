package com.devscafe.citymustgrow.core.sim;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.economy.DefaultEconomy;
import com.devscafe.citymustgrow.core.economy.Economy;
import com.devscafe.citymustgrow.core.economy.JobDefinition;
import com.devscafe.citymustgrow.core.economy.Yield;
import com.devscafe.citymustgrow.core.rules.DefaultRules;
import com.devscafe.citymustgrow.core.village.Boom;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.List;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/**
 * The balance harness (R1.15): standard scenarios simulated for 100 to 300 days with the standard
 * pipeline, each with the bounds the village's population and stock must stay within. A change to
 * the economy, the rules or the sim that breaks the balance (a village that explodes, starves in
 * a world that feeds it, or never runs out where it should) fails here, in the build, not in play.
 */
class BalanceScenariosTest {

    private static final long DAY = VillageSimulator.TICKS_PER_DAY;
    private static final ResourceId WOOD = ResourceId.parse("oak_log");
    private static final ResourceId BREAD = ResourceId.parse("bread");
    private static final long SEED = 7;

    /** A standard start: {@code population} villagers in {@code homes} beds, with food for {@code foodDays} days. */
    private record Scenario(String name, UnaryOperator<Economy> world, int population, int homes, int foodDays,
                            int days, int minPopulation, int maxPopulation, boolean mustRation) {

        static Scenario of(String name, UnaryOperator<Economy> world, int population, int homes, int foodDays, int days,
                           int minPopulation, int maxPopulation) {
            return new Scenario(name, world, population, homes, foodDays, days, minPopulation, maxPopulation, false);
        }

        Scenario rationing() {
            return new Scenario(name, world, population, homes, foodDays, days, minPopulation, maxPopulation, true);
        }
    }

    private static Economy without(Economy economy, ResourceId job) {
        return new Economy(economy.jobs().stream().filter(def -> !def.job().equals(job)).toList(), economy.diet());
    }

    private static Economy scaled(Economy economy, ResourceId job, double factor) {
        return new Economy(economy.jobs().stream().map(def -> !def.job().equals(job) ? def
                : new JobDefinition(def.job(), def.weight(), def.yields().stream()
                        .map(yield -> new Yield(yield.resource(), yield.perWorkerPerDay() * factor)).toList(),
                        def.finds())).toList(), economy.diet());
    }

    /**
     * What a village of {@code homes} beds holds at most: its beds and, as these villages never grow
     * out of the founding boom (the pure simulation raises no level), the settlers camping beyond them.
     */
    private static int room(int homes) {
        return homes + Boom.DEFAULT.pioneers();
    }

    static List<Scenario> scenarios() {
        return List.of(
                // Land, wood and room: the village fills its beds and its camp, and keeps eating.
                Scenario.of("fertile land", UnaryOperator.identity(), 6, 24, 10, 200, 20, room(24)),
                // No farmland at all: only the founding stock to eat; it runs out, people leave, nobody is invented.
                Scenario.of("no land", economy -> without(economy, DefaultEconomy.FARMER), 12, 24, 10, 150, 0, 12).rationing(),
                // No trees: wood stays at what it started with; food is unaffected, so the village still thrives.
                Scenario.of("no wood", economy -> without(economy, DefaultEconomy.WOODCUTTER), 6, 24, 10, 200, 20, room(24)),
                // An island: few beds, the village stops growing at them and its camp.
                Scenario.of("island", UnaryOperator.identity(), 4, 8, 10, 300, 7, room(8)),
                // A desert: crops give half; it must not die out, and stays within its beds and camp.
                Scenario.of("desert", economy -> scaled(economy, DefaultEconomy.FARMER, 0.5), 12, 24, 10, 300, 2, room(24)));
    }

    @TestFactory
    Stream<DynamicTest> scenarios_stay_within_their_bounds() {
        return scenarios().stream().map(scenario -> DynamicTest.dynamicTest(scenario.name(), () -> {
            var village = Village.found(new VillageId(new UUID(3, 4)),
                    VillageSite.at(Position.ORIGIN, Landscape.PLAINS), scenario.name(), SEED, 0L);
            village.growPopulation(scenario.population());
            village.updateHomes(scenario.homes());
            var economy = scenario.world().apply(DefaultEconomy.create());
            village.stockpile().deposit(BREAD, (long) scenario.foodDays() * scenario.population()
                    * economy.diet().nutritionPerVillager() / 4);
            village.stockpile().deposit(WOOD, 50);
            var simulator = new VillageSimulator(StandardSystems.of(economy, DefaultRules.book()), 10_000);

            int peak = 0;
            for (int day = 1; day <= scenario.days(); day++) {
                simulator.advanceTo(village, day * DAY);
                peak = Math.max(peak, village.population());
                assertThat(village.population()).as("day %d", day).isBetween(0, room(scenario.homes()));
                village.stockpile().snapshot().forEach((item, amount) -> assertThat(amount).as(item.toString()).isNotNegative());
            }

            assertThat(village.population()).as("population after %d days", scenario.days())
                    .isBetween(scenario.minPopulation(), scenario.maxPopulation());
            assertThat(peak).as("peak").isLessThanOrEqualTo(room(scenario.homes()));
            if (scenario.mustRation()) {
                assertThat(village.life().chronicle().entries()).extracting(entry -> entry.key())
                        .contains(Feeding.RATIONING_BEGINS);
            }
        }));
    }
}
