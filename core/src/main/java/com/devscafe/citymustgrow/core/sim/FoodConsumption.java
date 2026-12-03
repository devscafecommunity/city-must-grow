package com.devscafe.citymustgrow.core.sim;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Village;

/**
 * Each villager eats {@code perCapita} food per day. Every villager left unfed has a
 * {@link #LEAVE_CHANCE} chance of leaving the village (starvation pressure).
 */
public record FoodConsumption(ResourceId food, long perCapita) implements SimulationSystem {

    public static final double LEAVE_CHANCE = 0.25;

    @Override
    public void simulateDay(Village village, DayContext context) {
        long needed = village.population() * perCapita;
        long eaten = village.stockpile().withdrawUpTo(food, needed);
        long unfed = perCapita == 0 ? 0 : (needed - eaten + perCapita - 1) / perCapita;
        village.shrinkPopulation(Quantities.successes(unfed, LEAVE_CHANCE, context.random()));
    }
}
