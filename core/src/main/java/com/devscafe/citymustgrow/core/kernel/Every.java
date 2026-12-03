package com.devscafe.citymustgrow.core.kernel;

/** Throttles a recurring job: runs it on the first call and then once every {@code period} calls. */
public final class Every implements Runnable {

    private final int period;
    private final Runnable work;
    private int calls;

    private Every(int period, Runnable work) {
        this.period = period;
        this.work = work;
    }

    public static Runnable calls(int period, Runnable work) {
        if (period <= 0) {
            throw new IllegalArgumentException("period must be positive: " + period);
        }
        return new Every(period, work);
    }

    @Override
    public void run() {
        boolean due = calls % period == 0;
        calls = (calls + 1) % period;
        if (due) {
            work.run();
        }
    }
}
