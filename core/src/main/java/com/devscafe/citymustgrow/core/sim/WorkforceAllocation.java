package com.devscafe.citymustgrow.core.sim;

import com.devscafe.citymustgrow.core.economy.Economy;
import com.devscafe.citymustgrow.core.economy.WorkforcePlanner;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.TreeMap;

/**
 * Each morning, spreads the current population across the economy's jobs by weight, after
 * applying the job priorities the village's rules have set for today.
 */
public record WorkforceAllocation(Economy economy) implements SimulationSystem {

    @Override
    public void simulateDay(Village village, DayContext context) {
        var weights = new TreeMap<>(economy.weights());
        weights.replaceAll((job, weight) -> weight * village.policies().jobWeightFactor(job, context.day()));
        village.workforce().assign(WorkforcePlanner.plan(village.population(), weights));
    }
}
