package com.devscafe.citymustgrow.core.sim;

import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.village.Village;

/**
 * Villagers eat from the stockpile. Every villager left without a full day's nutrition has a
 * {@link #LEAVE_CHANCE} chance of leaving the village (starvation pressure).
 *
 * <p>Scarcity has consequences the village's log shows (R1.5): a day without enough food to feed
 * everyone, or to feed them tomorrow, is a hungry day; after
 * {@link com.devscafe.citymustgrow.core.village.Life#RATIONING_AFTER_DAYS} in a row the village is
 * rationing (no births: see {@link PopulationGrowth}), and it is logged when it starts, when people
 * leave hungry and when it ends.
 */
public record Feeding(Diet diet) implements SimulationSystem {

    public static final double LEAVE_CHANCE = 0.25;

    public static final String RATIONING_BEGINS = "rationing_begins";
    public static final String LEFT_HUNGRY = "left_hungry";
    public static final String RATIONING_ENDS = "rationing_ends";

    @Override
    public void simulateDay(Village village, DayContext context) {
        long need = diet.dailyNeed(village.population());
        long eaten = diet.eat(village.stockpile(), need);
        long perVillager = Math.max(1, diet.nutritionPerVillager());
        long unfed = Math.max(0, (need - eaten + perVillager - 1) / perVillager);
        int leaving = Quantities.successes(unfed, LEAVE_CHANCE, context.random());
        village.shrinkPopulation(leaving);

        var life = village.life();
        boolean shortOfFood = village.population() > 0
                && (unfed > 0 || diet.nutritionIn(village.stockpile()) < diet.dailyNeed(village.population()));
        if (shortOfFood) {
            if (life.hungryDay()) {
                life.chronicle().record(context.day(), RATIONING_BEGINS, village.population());
            }
        } else if (life.fedDay()) {
            life.chronicle().record(context.day(), RATIONING_ENDS, village.population());
        }
        if (leaving > 0) {
            life.chronicle().record(context.day(), LEFT_HUNGRY, leaving);
        }
    }
}
