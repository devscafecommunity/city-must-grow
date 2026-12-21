package com.devscafe.citymustgrow.core.tavern;

/**
 * The tavern's week (decision tavernas-e-mercenarios §4): who sits in a tavern changes every
 * {@link #DAYS} days of the world, for everyone at once.
 */
public final class Week {

    public static final int DAYS = 7;

    private Week() {
    }

    /** The week a day of the world falls in. */
    public static long of(long day) {
        return Math.floorDiv(day, DAYS);
    }
}
