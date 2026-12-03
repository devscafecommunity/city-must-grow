package com.devscafe.citymustgrow.core.kernel;

/** Manual monotonic timer for tests: time only moves when the test says so. */
final class FakeTickTimer implements TickTimer {

    private long now;

    @Override
    public long nanoTime() {
        return now;
    }

    void advance(long nanos) {
        now += nanos;
    }
}
