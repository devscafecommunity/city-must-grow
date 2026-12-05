package com.devscafe.citymustgrow.core.work;

import com.devscafe.citymustgrow.core.village.Position;

/**
 * Walk somewhere and do one thing there (light a lamp, mend a golem): the worker walks to
 * {@code place} and, once within {@link #REACH} of it, does {@code deed} once. It gives up after
 * {@link #PATIENCE} steps without getting there, so a place nobody can reach never holds a worker.
 */
public final class ErrandTask implements WorkerTask {

    /** Close enough to reach the place with a hand. */
    public static final double REACH = 3;
    /** Steps (half seconds) before giving up: two minutes. */
    public static final int PATIENCE = 240;

    private final WorkerBody body;
    private final Position place;
    private final Runnable deed;
    private int steps;
    private boolean finished;

    public ErrandTask(WorkerBody body, Position place, Runnable deed) {
        this.body = body;
        this.place = place;
        this.deed = deed;
    }

    @Override
    public void step() {
        if (finished) {
            return;
        }
        if (body.isNear(place, REACH)) {
            finished = true;
            deed.run();
            return;
        }
        if (++steps > PATIENCE) {
            finished = true;
            return;
        }
        body.walkTo(place);
    }

    @Override
    public void stop() {
        finished = true;
    }

    @Override
    public boolean finished() {
        return finished;
    }

    public Position place() {
        return place;
    }
}
