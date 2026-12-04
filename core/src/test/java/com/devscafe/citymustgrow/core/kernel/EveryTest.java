package com.devscafe.citymustgrow.core.kernel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class EveryTest {

    private final AtomicLong now = new AtomicLong();
    private final List<Long> runs = new ArrayList<>();
    private final Runnable job = Every.ticks(10, now::get, () -> runs.add(now.get()));

    private void callAt(long... times) {
        for (long time : times) {
            now.set(time);
            job.run();
        }
    }

    @Test
    void runs_on_the_first_call_and_then_once_per_period_of_game_time() {
        callAt(0, 1, 5, 9, 10, 11, 25, 34, 35);

        assertThat(runs).containsExactly(0L, 10L, 25L, 35L);
    }

    @Test
    void stays_on_schedule_even_when_the_scheduler_calls_it_rarely() {
        // A busy scheduler may only reach the job every 7 ticks: it must not slow down to 70.
        callAt(0, 7, 14, 21, 28, 35);

        assertThat(runs).containsExactly(0L, 14L, 28L);
    }

    @Test
    void period_must_be_positive() {
        assertThatThrownBy(() -> Every.ticks(0, now::get, () -> { })).isInstanceOf(IllegalArgumentException.class);
    }
}
