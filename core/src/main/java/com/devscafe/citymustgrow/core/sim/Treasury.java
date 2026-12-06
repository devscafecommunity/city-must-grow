package com.devscafe.citymustgrow.core.sim;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Village;

/**
 * The treasury's own sources and sinks, once a day (R4.7). Besides what players and caravans pay
 * and what miners find, the village:
 * <ul>
 *   <li>takes in {@link #DUES_PER_VILLAGER} emeralds per villager (dues: its own income, never zero
 *       while anyone lives there, so no village stays broke for good);</li>
 *   <li>pays {@link #UPKEEP_PER_LOT} per building it keeps up, never more than it has (upkeep it
 *       cannot pay waits; there is no debt);</li>
 *   <li>spends {@link #SPENDING_BASIS_POINTS} of whatever it holds above its ceiling
 *       ({@link #ceiling}: {@link #CEILING_BASE} plus {@link #CEILING_PER_VILLAGER} per villager) on
 *       village life, so emeralds piling up from trade do not grow without end.</li>
 * </ul>
 * Fractions are carried over whole days without any random draw: a village of 7 takes in 7 emeralds
 * every 10 days, to the day, and the rest of the simulation draws the same numbers as before.
 */
public record Treasury() implements SimulationSystem {

    /** The treasury: the emeralds in the stockpile (the market's currency). */
    static final ResourceId EMERALD = ResourceId.parse("emerald");
    /** Emeralds a villager brings in a day: one every ten days. */
    public static final double DUES_PER_VILLAGER = 0.1;
    /** Emeralds a building costs to keep up a day: one every twenty days. */
    public static final double UPKEEP_PER_LOT = 0.05;
    public static final long CEILING_BASE = 64;
    public static final long CEILING_PER_VILLAGER = 16;
    /** Share (basis points) of the treasury above its ceiling spent each day. */
    public static final long SPENDING_BASIS_POINTS = 1_000;

    @Override
    public void simulateDay(Village village, DayContext context) {
        var stock = village.stockpile();
        long dues = share(village.population() * DUES_PER_VILLAGER, context.day());
        stock.deposit(EMERALD, dues);
        long upkeep = share(village.plan().lots().size() * UPKEEP_PER_LOT, context.day());
        stock.withdrawUpTo(EMERALD, upkeep);
        long above = stock.amount(EMERALD) - ceiling(village.population());
        if (above > 0) {
            stock.withdrawUpTo(EMERALD, Math.max(1, above * SPENDING_BASIS_POINTS / 10_000));
        }
    }

    /** The most a village of this size keeps in its treasury before it spends the rest. */
    public static long ceiling(int population) {
        return CEILING_BASE + CEILING_PER_VILLAGER * Math.max(0, population);
    }

    /** Today's whole share of a daily {@code rate}: what the days so far add up to, minus what yesterday did. */
    static long share(double rate, long day) {
        if (rate <= 0 || day < 0) {
            return 0;
        }
        return (long) Math.floor(rate * (day + 1)) - (long) Math.floor(rate * day);
    }
}
