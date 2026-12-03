package com.devscafe.citymustgrow.core.sim;

import com.devscafe.citymustgrow.core.economy.Economy;
import java.util.List;

/** The standard daily pipeline, in order: allocate work, produce, eat, grow. */
public final class StandardSystems {

    public static final int RESERVE_DAYS = 3;
    public static final double BIRTH_CHANCE = 0.2;

    private StandardSystems() {
    }

    public static List<SimulationSystem> forEconomy(Economy economy) {
        return List.of(
                new WorkforceAllocation(economy),
                new JobProduction(economy),
                new Feeding(economy.diet()),
                new PopulationGrowth(economy.diet(), RESERVE_DAYS, BIRTH_CHANCE));
    }
}
