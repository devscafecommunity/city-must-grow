package com.devscafe.citymustgrow.core.sim;

import com.devscafe.citymustgrow.core.economy.Economy;
import com.devscafe.citymustgrow.core.village.Village;

/** Abstract production: every worker yields its job's resources into the village stockpile. */
public record JobProduction(Economy economy) implements SimulationSystem {

    @Override
    public void simulateDay(Village village, DayContext context) {
        for (var job : economy.jobs()) {
            int workers = village.workforce().workers(job.job());
            for (var output : job.yields()) {
                long amount = Quantities.stochasticRound(workers * output.perWorkerPerDay(), context.random());
                village.stockpile().deposit(output.resource(), amount);
            }
        }
    }
}
