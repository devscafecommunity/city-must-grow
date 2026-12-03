package com.devscafe.citymustgrow.core.sim;

import com.devscafe.citymustgrow.core.economy.Economy;
import com.devscafe.citymustgrow.core.economy.JobDefinition;
import com.devscafe.citymustgrow.core.economy.Yield;
import com.devscafe.citymustgrow.core.village.Village;

/**
 * Abstract production: every worker yields its job's resources into the village stockpile.
 *
 * <p>Work already delivered physically (in loaded chunks) during the day counts first: only the
 * missing fraction of the job's expected output is produced abstractly. Unloaded villages
 * deliver nothing physically, so they get the full abstract output.
 */
public record JobProduction(Economy economy) implements SimulationSystem {

    @Override
    public void simulateDay(Village village, DayContext context) {
        for (var job : economy.jobs()) {
            int workers = village.workforce().workers(job.job());
            double remaining = remainingFraction(job, workers, village.workLedger().settle(job.job()));
            for (var output : job.yields()) {
                double expected = workers * output.perWorkerPerDay() * remaining;
                village.stockpile().deposit(output.resource(), Quantities.stochasticRound(expected, context.random()));
            }
        }
        village.workLedger().clear(); // deliveries for jobs the economy no longer has
    }

    private static double remainingFraction(JobDefinition job, int workers, long delivered) {
        double expectedUnits = workers * job.yields().stream().mapToDouble(Yield::perWorkerPerDay).sum();
        return expectedUnits == 0 ? 0 : Math.max(0, 1 - delivered / expectedUnits);
    }
}
