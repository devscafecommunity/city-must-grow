package com.devscafe.citymustgrow.core.sim;

import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.village.Village;

/**
 * Villagers eat from the stockpile. Every villager left without a full day's nutrition has a
 * {@link #LEAVE_CHANCE} chance of leaving the village (starvation pressure).
 */
public record Feeding(Diet diet) implements SimulationSystem {

    public static final double LEAVE_CHANCE = 0.25;

    @Override
    public void simulateDay(Village village, DayContext context) {
        long need = diet.dailyNeed(village.population());
        long eaten = diet.eat(village.stockpile(), need);
        long perVillager = Math.max(1, diet.nutritionPerVillager());
        long unfed = Math.max(0, (need - eaten + perVillager - 1) / perVillager);
        village.shrinkPopulation(Quantities.successes(unfed, LEAVE_CHANCE, context.random()));
    }
}
