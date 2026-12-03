package com.devscafe.citymustgrow.core.kernel;

/** Vanilla time units. */
public final class GameTime {

    public static final long TICKS_PER_DAY = 24_000L;

    private GameTime() {
    }

    public static long day(long gameTime) {
        return Math.floorDiv(gameTime, TICKS_PER_DAY);
    }
}
