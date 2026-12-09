package com.devscafe.citymustgrow.core.work;

import com.devscafe.citymustgrow.core.village.Position;

/**
 * Walk somewhere and do one thing there (light a lamp, mend a golem): the worker walks to
 * {@code place} and, once within {@link #REACH} of it, does {@code deed} once. It gives up after
 * {@link #PATIENCE} steps without getting there, so a place nobody can reach never holds a worker;
 * whoever sent it is told ({@code givenUp}), so it is not sent to the same place straight away.
 */
public final class ErrandTask implements WorkerTask {

    /** Close enough to reach the place with a hand. */
    public static final double REACH = 3;
    /** Steps (half seconds) before giving up: two minutes. */
    public static final int PATIENCE = 240;

    private final WorkerBody body;
    private final Position place;
    private final Runnable deed;
    private final Runnable givenUp;
    private int steps;
    private boolean finished;

    public ErrandTask(WorkerBody body, Position place, Runnable deed) {
        this(body, place, deed, () -> { });
    }

    public ErrandTask(WorkerBody body, Position place, Runnable deed, Runnable givenUp) {
        this.body = body;
        this.place = place;
        this.deed = deed;
        this.givenUp = givenUp;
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
            givenUp.run();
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
