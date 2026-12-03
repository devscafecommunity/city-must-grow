package com.devscafe.citymustgrow.core.kernel;

/** What one {@link TickScheduler#tick()} did; feeds the in-game profiler. */
public record TickReport(int jobsRun, int jobsPending, long elapsedNanos) {
}
