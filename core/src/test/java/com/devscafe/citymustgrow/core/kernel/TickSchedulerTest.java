package com.devscafe.citymustgrow.core.kernel;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class TickSchedulerTest {

    private final FakeTickTimer timer = new FakeTickTimer();
    private final List<String> log = new ArrayList<>();

    private Runnable job(String name, long costNanos) {
        return () -> {
            log.add(name);
            timer.advance(costNanos);
        };
    }

    @Test
    void runs_every_job_when_the_budget_allows() {
        var scheduler = new TickScheduler(timer, 1_000);
        scheduler.add(job("a", 100));
        scheduler.add(job("b", 100));

        var report = scheduler.tick();

        assertThat(log).containsExactly("a", "b");
        assertThat(report.jobsRun()).isEqualTo(2);
        assertThat(report.jobsPending()).isZero();
        assertThat(report.elapsedNanos()).isEqualTo(200);
    }

    @Test
    void stops_when_the_budget_is_exhausted() {
        var scheduler = new TickScheduler(timer, 250);
        scheduler.add(job("a", 100));
        scheduler.add(job("b", 100));
        scheduler.add(job("c", 100));
        scheduler.add(job("d", 100));

        var report = scheduler.tick();

        assertThat(log).containsExactly("a", "b", "c");
        assertThat(report.jobsPending()).isEqualTo(1);
    }

    @Test
    void an_unlimited_budget_runs_every_job_and_a_new_budget_applies_from_the_next_tick() {
        var scheduler = new TickScheduler(timer, 150);
        scheduler.add(job("a", 100));
        scheduler.add(job("b", 100));
        scheduler.add(job("c", 100));

        scheduler.budget(Long.MAX_VALUE);
        assertThat(scheduler.tick().jobsRun()).isEqualTo(3);
        scheduler.budget(150);
        assertThat(scheduler.tick().jobsRun()).isEqualTo(2);
    }

    @Test
    void resumes_round_robin_so_no_job_starves() {
        var scheduler = new TickScheduler(timer, 150);
        scheduler.add(job("a", 100));
        scheduler.add(job("b", 100));
        scheduler.add(job("c", 100));

        scheduler.tick();
        scheduler.tick();
        scheduler.tick();

        assertThat(log).containsExactly("a", "b", "c", "a", "b", "c");
    }

    @Test
    void always_makes_progress_even_if_one_job_exceeds_the_budget() {
        var scheduler = new TickScheduler(timer, 10);
        scheduler.add(job("slow", 1_000));

        scheduler.tick();
        scheduler.tick();

        assertThat(log).containsExactly("slow", "slow");
    }

    @Test
    void removed_jobs_no_longer_run() {
        var scheduler = new TickScheduler(timer, 1_000);
        var handle = scheduler.add(job("a", 1));
        scheduler.add(job("b", 1));

        handle.cancel();
        scheduler.tick();

        assertThat(log).containsExactly("b");
    }

    @Test
    void empty_scheduler_reports_nothing_run() {
        assertThat(new TickScheduler(timer, 10).tick().jobsRun()).isZero();
    }

    @Test
    void a_failing_job_is_reported_and_the_others_still_run() {
        var failures = new ArrayList<RuntimeException>();
        var scheduler = new TickScheduler(timer, 1_000, failures::add);
        scheduler.add(() -> {
            throw new IllegalStateException("broken system");
        });
        scheduler.add(job("b", 100));

        scheduler.tick();
        scheduler.tick();

        assertThat(failures).hasSize(2).allMatch(failure -> failure.getMessage().equals("broken system"));
        assertThat(log).containsExactly("b", "b");
    }
}
