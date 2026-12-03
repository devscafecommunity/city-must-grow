package com.devscafe.citymustgrow.core.port;

/** Port: monotonic in-game time in ticks (vanilla {@code gameTime}, not the day/night time). */
@FunctionalInterface
public interface GameClock {

    long gameTime();
}
