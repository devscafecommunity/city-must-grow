package com.devscafe.citymustgrow.core.port;

/** Game clock moved by hand in tests. */
public final class ManualGameClock implements GameClock {

    private long gameTime;

    @Override
    public long gameTime() {
        return gameTime;
    }

    public void advance(long ticks) {
        gameTime += ticks;
    }
}
