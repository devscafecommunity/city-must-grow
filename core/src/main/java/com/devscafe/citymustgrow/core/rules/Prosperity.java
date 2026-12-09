package com.devscafe.citymustgrow.core.rules;

import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.village.Plots;
import com.devscafe.citymustgrow.core.village.Storage;
import com.devscafe.citymustgrow.core.village.Village;

/**
 * How well a village is doing, from 0 to 100, out of what it already measures: food put by, beds
 * to spare, a treasury, goods in stock and the kinds of buildings it has raised. Each part has a
 * ceiling, so plenty of one never makes up for none of another. A village of nobody has none.
 *
 * <p>The higher levels ask for it, and it is what a village works on when nothing presses.
 */
public final class Prosperity {

    public static final int FOOD = 25;
    public static final int BEDS = 15;
    public static final int TREASURY = 15;
    public static final int GOODS = 15;
    public static final int BUILDINGS = 30;

    /** Days of food that fill the food part. */
    public static final double FULL_FOOD_DAYS = 6;
    /** Free beds, as a share of the people, that fill the beds part: a quarter. */
    public static final int PEOPLE_PER_FREE_BED = 4;
    /** Emeralds a villager that fill the treasury part, and the least a full treasury holds. */
    public static final int EMERALDS_PER_VILLAGER = 4;
    public static final int LEAST_FULL_TREASURY = 16;
    /** Kinds of goods, with at least {@link #A_FAIR_AMOUNT} of each, that fill the goods part. */
    public static final int FULL_GOODS = 8;
    public static final long A_FAIR_AMOUNT = 16;
    /** Kinds of buildings standing that fill the buildings part. */
    public static final int FULL_BUILDINGS = 6;

    /** What each part gives, up to its ceiling. */
    public record Parts(int food, int beds, int treasury, int goods, int buildings) {

        public static final Parts NONE = new Parts(0, 0, 0, 0, 0);

        public int total() {
            return food + beds + treasury + goods + buildings;
        }
    }

    private Prosperity() {
    }

    public static Parts of(Village village, Diet diet) {
        int people = village.population();
        if (people <= 0) {
            return Parts.NONE;
        }
        double freeBeds = Math.max(0, village.homes() - people);
        long emeralds = village.stockpile().amount(Storage.MONEY);
        long goods = village.stockpile().snapshot().entrySet().stream()
                .filter(held -> !held.getKey().equals(Storage.MONEY) && held.getValue() >= A_FAIR_AMOUNT)
                .count();
        var rising = village.underway();
        long kinds = village.plan().lots().stream()
                .filter(lot -> !Plots.isPlot(lot) && rising.filter(lot::equals).isEmpty())
                .map(lot -> lot.building())
                .distinct()
                .count();
        return new Parts(
                part(FOOD, VillageMetrics.foodDays(village, diet) / FULL_FOOD_DAYS),
                part(BEDS, freeBeds * PEOPLE_PER_FREE_BED / people),
                part(TREASURY, (double) emeralds / Math.max(LEAST_FULL_TREASURY, (long) EMERALDS_PER_VILLAGER * people)),
                part(GOODS, (double) goods / FULL_GOODS),
                part(BUILDINGS, (double) kinds / FULL_BUILDINGS));
    }

    private static int part(int ceiling, double share) {
        return (int) Math.floor(ceiling * Math.max(0, Math.min(1, share)));
    }
}
