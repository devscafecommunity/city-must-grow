package com.devscafe.citymustgrow.core.bandit;

/**
 * A player's encounters so far: the last one, and how many on the day of the last one.
 *
 * @param lastTick the game tick of the last encounter ({@link Long#MIN_VALUE}: none yet)
 * @param day      the day of the last encounter
 * @param today    how many encounters on that day
 */
public record Ledger(long lastTick, long day, int today) {

    /** Never met a band. */
    public static final Ledger NONE = new Ledger(Long.MIN_VALUE, Long.MIN_VALUE, 0);

    /** How many encounters on {@code day}. */
    public int on(long day) {
        return day == this.day ? today : 0;
    }

    /** The ledger with one more encounter at {@code tick} of {@code day}. */
    public Ledger met(long tick, long day) {
        return new Ledger(tick, day, on(day) + 1);
    }

    /** Ticks since the last encounter, {@link Long#MAX_VALUE} for none. */
    public long since(long tick) {
        return lastTick == Long.MIN_VALUE ? Long.MAX_VALUE : tick - lastTick;
    }
}
