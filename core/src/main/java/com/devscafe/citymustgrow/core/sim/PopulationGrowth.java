package com.devscafe.citymustgrow.core.sim;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Village;

/**
 * A village with at least two villagers and a food reserve of {@code reservePerCapita} per
 * villager gains one villager per day with probability {@code birthChance}.
 */
public record PopulationGrowth(ResourceId food, long reservePerCapita, double birthChance)
        implements SimulationSystem {

    public static final int MIN_PARENTS = 2;

    @Override
    public void simulateDay(Village village, DayContext context) {
        boolean canGrow = village.population() >= MIN_PARENTS
                && village.stockpile().amount(food) >= village.population() * reservePerCapita;
        village.growPopulation(canGrow && context.random().chance(birthChance) ? 1 : 0);
    }
}
