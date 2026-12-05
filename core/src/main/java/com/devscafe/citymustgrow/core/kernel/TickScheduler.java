package com.devscafe.citymustgrow.core.kernel;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Runs recurring simulation jobs within a fixed time budget per server tick.
 *
 * <p>Jobs are served round-robin and each tick resumes after the last job served, so a busy
 * server degrades to "every job runs less often" instead of starving some jobs. At least one
 * job runs per tick, guaranteeing progress even if a single job exceeds the budget.
 *
 * <p>A job that throws does not take the others down: the failure goes to {@code onFailure} (the
 * server logs it) and the next job runs. Without a handler, failures propagate (tests see them).
 *
 * <p>Server-thread only.
 */
public final class TickScheduler {

    private final TickTimer timer;
    private long budgetNanos;
    private final Consumer<RuntimeException> onFailure;
    private final List<Job> jobs = new ArrayList<>();
    private int cursor;

    public TickScheduler(TickTimer timer, long budgetNanos) {
        this(timer, budgetNanos, failure -> {
            throw failure;
        });
    }

    /** @param onFailure told about any exception a job throws; the scheduler then goes on */
    public TickScheduler(TickTimer timer, long budgetNanos, Consumer<RuntimeException> onFailure) {
        this.timer = Objects.requireNonNull(timer, "timer");
        this.budgetNanos = budgetNanos;
        this.onFailure = Objects.requireNonNull(onFailure, "onFailure");
    }

    /** A new time budget per tick from the next tick on ({@link Long#MAX_VALUE}: every job, every tick). */
    public void budget(long nanos) {
        budgetNanos = nanos;
    }

    public JobHandle add(Runnable work) {
        var job = new Job(Objects.requireNonNull(work, "work"));
        jobs.add(job);
        return job::cancel;
    }

    public TickReport tick() {
        purgeCancelled();
        long start = timer.nanoTime();
        int run = 0;
        while (run < jobs.size() && (run == 0 || timer.nanoTime() - start < budgetNanos)) {
            try {
                jobs.get(cursor).run();
            } catch (RuntimeException failure) {
                onFailure.accept(failure);
            }
            cursor = (cursor + 1) % jobs.size();
            run++;
        }
        return new TickReport(run, jobs.size() - run, timer.nanoTime() - start);
    }

    private void purgeCancelled() {
        for (int i = jobs.size() - 1; i >= 0; i--) {
            removeIfCancelled(i);
        }
        cursor = jobs.isEmpty() ? 0 : cursor % jobs.size();
    }

    private void removeIfCancelled(int index) {
        if (!jobs.get(index).cancelled) {
            return;
        }
        jobs.remove(index);
        cursor -= index < cursor ? 1 : 0;
    }

    private static final class Job {

        private final Runnable work;
        private boolean cancelled;

        private Job(Runnable work) {
            this.work = work;
        }

        private void run() {
            if (!cancelled) {
                work.run();
            }
        }

        private void cancel() {
            cancelled = true;
        }
    }
}
