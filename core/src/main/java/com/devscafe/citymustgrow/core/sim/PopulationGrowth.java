package com.devscafe.citymustgrow.core.sim;

import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.village.Village;

/**
 * A village gains one villager per day with probability {@code birthChance} when it has at
 * least two villagers, a free home (vanilla villagers also need a bed to breed) and food for
 * {@code reserveDays} days. A village that is rationing ({@link com.devscafe.citymustgrow.core.village.Life#rationing()})
 * has no births.
 */
public record PopulationGrowth(Diet diet, int reserveDays, double birthChance) implements SimulationSystem {

    public static final int MIN_PARENTS = 2;

    @Override
    public void simulateDay(Village village, DayContext context) {
        boolean canGrow = village.population() >= MIN_PARENTS
                && !village.life().rationing()
                && village.population() < village.homes()
                && diet.nutritionIn(village.stockpile()) >= diet.dailyNeed(village.population()) * reserveDays;
        village.growPopulation(canGrow && context.random().chance(birthChance) ? 1 : 0);
    }
}
