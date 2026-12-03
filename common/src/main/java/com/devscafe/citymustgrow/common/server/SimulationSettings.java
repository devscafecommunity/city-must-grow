package com.devscafe.citymustgrow.common.server;

import com.devscafe.citymustgrow.core.economy.DefaultEconomy;
import com.devscafe.citymustgrow.core.rules.DefaultRules;
import com.devscafe.citymustgrow.core.sim.StandardSystems;
import com.devscafe.citymustgrow.core.sim.VillageSimulator;


/**
 * Tunables of the simulation. Hard-coded defaults for now; they move to config and data
 * packs together with the rules engine.
 */
public record SimulationSettings(long tickBudgetNanos, int detectionPeriodTicks, VillageSimulator simulator) {

    private static final long DEFAULT_TICK_BUDGET_NANOS = 2_000_000L;
    private static final int DEFAULT_MAX_CATCH_UP_DAYS = 60;
    /** Village detection around players runs every 5 seconds per dimension. */
    private static final int DEFAULT_DETECTION_PERIOD_TICKS = 100;

    public static SimulationSettings defaults() {
        var simulator = new VillageSimulator(
                StandardSystems.of(DefaultEconomy.create(), DefaultRules.book()), DEFAULT_MAX_CATCH_UP_DAYS);
        return new SimulationSettings(DEFAULT_TICK_BUDGET_NANOS, DEFAULT_DETECTION_PERIOD_TICKS, simulator);
    }
}
