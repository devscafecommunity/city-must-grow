package com.devscafe.citymustgrow.common.server;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.sim.AbstractProduction;
import com.devscafe.citymustgrow.core.sim.FoodConsumption;
import com.devscafe.citymustgrow.core.sim.PopulationGrowth;
import com.devscafe.citymustgrow.core.sim.VillageSimulator;
import java.util.List;

/**
 * Tunables of the simulation. Hard-coded defaults for now; they move to config and data
 * packs together with the rules engine.
 */
public record SimulationSettings(long tickBudgetNanos, int detectionPeriodTicks, VillageSimulator simulator) {

    private static final long DEFAULT_TICK_BUDGET_NANOS = 2_000_000L;
    private static final int DEFAULT_MAX_CATCH_UP_DAYS = 60;
    /** Village detection around players runs every 5 seconds per dimension. */
    private static final int DEFAULT_DETECTION_PERIOD_TICKS = 100;
    private static final ResourceId FOOD = ResourceId.parse("bread");

    public static SimulationSettings defaults() {
        var simulator = new VillageSimulator(List.of(
                new AbstractProduction(FOOD, 1.2),
                new FoodConsumption(FOOD, 1),
                new PopulationGrowth(FOOD, 3, 0.2)), DEFAULT_MAX_CATCH_UP_DAYS);
        return new SimulationSettings(DEFAULT_TICK_BUDGET_NANOS, DEFAULT_DETECTION_PERIOD_TICKS, simulator);
    }
}
