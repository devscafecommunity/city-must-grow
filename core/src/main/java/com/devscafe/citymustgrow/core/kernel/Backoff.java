package com.devscafe.citymustgrow.core.kernel;

/**
 * How much of its time budget the mod may use when the server is struggling. The mod's jobs are
 * the first thing to give way: while ticks fit comfortably in the time one is allowed (the tick
 * rate's period) the budget is whole; as ticks take longer it shrinks, down to a floor of
 * {@link #FLOOR_PERCENT}% once ticks take the whole period or more, and grows back by itself as
 * the server recovers. The scheduler always runs at least one job per tick, so nothing starves.
 */
public final class Backoff {

    /** Ticks up to this share of the tick period leave the budget whole. */
    public static final int COMFORT_PERCENT = 50;
    /** The budget never goes below this share of its base. */
    public static final int FLOOR_PERCENT = 10;

    private Backoff() {
    }

    /**
     * The budget to use this tick.
     *
     * @param baseNanos the configured budget
     * @param averageTickNanos how long ticks have been taking, on average
     * @param periodNanos how long a tick is allowed to take (50 ms at 20 ticks a second)
     */
    public static long budget(long baseNanos, long averageTickNanos, long periodNanos) {
        if (baseNanos == Long.MAX_VALUE || periodNanos <= 0) {
            return baseNanos;
        }
        long comfort = periodNanos * COMFORT_PERCENT / 100;
        if (averageTickNanos <= comfort) {
            return baseNanos;
        }
        long floor = Math.max(1, baseNanos * FLOOR_PERCENT / 100);
        if (averageTickNanos >= periodNanos) {
            return floor;
        }
        double over = (double) (averageTickNanos - comfort) / (periodNanos - comfort);
        return Math.max(floor, Math.round(baseNanos - over * (baseNanos - floor)));
    }
}
