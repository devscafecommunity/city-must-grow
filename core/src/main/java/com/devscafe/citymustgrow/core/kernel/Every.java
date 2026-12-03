package com.devscafe.citymustgrow.core.kernel;

import java.util.function.LongSupplier;

/**
 * Throttles a recurring job by elapsed game time: it runs on the first call and then whenever at
 * least {@code period} ticks have passed since its last run. Measuring time (not calls) keeps the
 * rate right when a busy {@link TickScheduler} reaches the job less often than every tick.
 */
public final class Every implements Runnable {

    private final long period;
    private final LongSupplier clock;
    private final Runnable work;
    private boolean ranBefore;
    private long lastRun;

    private Every(long period, LongSupplier clock, Runnable work) {
        this.period = period;
        this.clock = clock;
        this.work = work;
    }

    public static Runnable ticks(long period, LongSupplier clock, Runnable work) {
        if (period <= 0) {
            throw new IllegalArgumentException("period must be positive: " + period);
        }
        return new Every(period, clock, work);
    }

    @Override
    public void run() {
        long now = clock.getAsLong();
        if (ranBefore && now - lastRun < period) {
            return;
        }
        ranBefore = true;
        lastRun = now;
        work.run();
    }
}
