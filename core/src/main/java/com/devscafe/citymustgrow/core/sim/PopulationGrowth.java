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
 *
 * <p>Births are children of the village's couples in its {@link com.devscafe.citymustgrow.core.village.Census};
 * the world adapter gives each one a body when the village is near a player.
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
        village.bear(births);
    }

    /** How many villagers the village could gain today: its free homes, its couples, and the mouths its food can take. */
    int mostBirths(Village village) {
        return outlook(village).most();
    }

    /**
     * Why the village grows or not today: free beds, couples (half the people), how many its food
     * keeps for {@code reserveDays}, and whether it is rationing.
     */
    public Outlook outlook(Village village) {
        int people = village.population();
        long fed = diet.dailyNeed(1) <= 0 || reserveDays <= 0 ? Integer.MAX_VALUE
                : diet.nutritionIn(village.stockpile()) / (diet.dailyNeed(1) * reserveDays);
        int freeBeds = Math.max(0, village.homes() - people);
        boolean rationing = village.life().rationing();
        long room = Math.min(freeBeds, people / 2);
        int most = people < MIN_PARENTS || rationing ? 0 : (int) Math.max(0, Math.min(room, fed - people));
        return new Outlook(people, freeBeds, people / 2, fed, rationing, most);
    }

    /**
     * @param people    how many live in the village
     * @param freeBeds  beds no one sleeps in
     * @param couples   at most half the people
     * @param fedPeople how many the stock feeds for the reserve days
     * @param rationing no births while rationing
     * @param most      at most this many births today (each with {@code birthChance})
     */
    public record Outlook(int people, int freeBeds, int couples, long fedPeople, boolean rationing, int most) {
    }
}
