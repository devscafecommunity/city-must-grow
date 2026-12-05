package com.devscafe.citymustgrow.core.colony;

/**
 * What a village must have before it sends colonists out (R2.20).
 *
 * @param population       villagers the village must have
 * @param minScore         the least score (0..100) a site needs
 * @param cartographerLevel level the village's cartographer must have
 * @param foodDays         days of food the stock must cover
 * @param cooldownDays     days between two searches
 */
public record Requirements(int population, int minScore, int cartographerLevel, int foodDays, int cooldownDays) {

    public static final int MAX_CARTOGRAPHER_LEVEL = 5;

    public Requirements {
        if (population < 0 || minScore < 0 || cartographerLevel < 0 || foodDays < 0 || cooldownDays < 0) {
            throw new IllegalArgumentException("requirements are not negative");
        }
    }

    /** These requirements raised by {@code steps} times {@code step}, within what the rules allow. */
    public Requirements raised(Requirements step, int steps) {
        return new Requirements(population + step.population * steps,
                Math.min(100, minScore + step.minScore * steps),
                Math.min(MAX_CARTOGRAPHER_LEVEL, cartographerLevel + step.cartographerLevel * steps),
                foodDays + step.foodDays * steps, cooldownDays + step.cooldownDays * steps);
    }
}
