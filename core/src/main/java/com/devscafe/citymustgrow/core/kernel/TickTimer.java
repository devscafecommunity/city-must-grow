package com.devscafe.citymustgrow.core.kernel;

/** Port: monotonic time source used only to enforce per-tick budgets, never by game logic. */
@FunctionalInterface
public interface TickTimer {

    long nanoTime();
}
