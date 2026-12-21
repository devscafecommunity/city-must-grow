package com.devscafe.citymustgrow.core.governance;

/**
 * The tax a king lays on his village: emeralds a villager pays him a day, out of the village's
 * stock, and what it does to the people's contentment. A village's own dues are 0.1 emerald a
 * villager a day ({@code Treasury}): a medium tax takes all of them.
 */
public enum Tax {
    NONE(0, 1),
    LOW(50, -1),
    MEDIUM(100, -2),
    HIGH(200, -5);

    /** Thousandths of an emerald a villager pays a day. */
    private final int perMille;
    private final int mood;

    Tax(int perMille, int mood) {
        this.perMille = perMille;
        this.mood = mood;
    }

    /** What the tax does to contentment each day. */
    public int mood() {
        return mood;
    }

    public int perMille() {
        return perMille;
    }

    /**
     * Emeralds {@code population} people pay on {@code day}: fractions carried over whole days
     * without a draw (a village of 10 at a low tax pays 1 every other day, to the day).
     */
    public long due(int population, long day) {
        long rate = (long) perMille * Math.max(0, population);
        return Math.floorDiv(rate * (day + 1), 1000) - Math.floorDiv(rate * day, 1000);
    }
}
