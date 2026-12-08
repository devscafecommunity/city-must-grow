package com.devscafe.citymustgrow.core.sim;

import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.village.Village;

/**
 * Houses pull people: every day each free home may bring one villager, with probability
 * {@code birthChance}. A village needs at least two villagers for that, and no more homes fill in
 * a day than it has couples (half its people) or than its food allows: the stock must feed the
 * grown village for {@code reserveDays} days. A village that is rationing
 * ({@link com.devscafe.citymustgrow.core.village.Life#rationing()}) has no births.
 *
 * <p>So the pace is set by what the village builds, not by the calendar: a village with one spare
 * bed grows slowly, one that keeps a quarter of its beds free (the shelter need) grows with its size.
 */
public record PopulationGrowth(Diet diet, int reserveDays, double birthChance) implements SimulationSystem {

    public static final int MIN_PARENTS = 2;

    @Override
    public void simulateDay(Village village, DayContext context) {
        int births = 0;
        for (int home = mostBirths(village); home > 0; home--) {
            if (context.random().chance(birthChance)) {
                births++;
            }
        }
        village.growPopulation(births);
    }

    /** How many villagers the village could gain today: its free homes, its couples, and the mouths its food can take. */
    int mostBirths(Village village) {
        if (village.population() < MIN_PARENTS || village.life().rationing()) {
            return 0;
        }
        long fed = diet.dailyNeed(1) <= 0 || reserveDays <= 0 ? Integer.MAX_VALUE
                : diet.nutritionIn(village.stockpile()) / (diet.dailyNeed(1) * reserveDays);
        long room = Math.min(village.homes() - village.population(), village.population() / 2);
        return (int) Math.max(0, Math.min(room, fed - village.population()));
    }
}
