package com.devscafe.citymustgrow.core.sim;

import com.devscafe.citymustgrow.core.economy.Economy;
import com.devscafe.citymustgrow.core.economy.WorkforcePlanner;
import com.devscafe.citymustgrow.core.village.Village;

/** Each morning, spreads the current population across the economy's jobs by weight. */
public record WorkforceAllocation(Economy economy) implements SimulationSystem {

    @Override
    public void simulateDay(Village village, DayContext context) {
        village.workforce().assign(WorkforcePlanner.plan(village.population(), economy.weights()));
    }
}
