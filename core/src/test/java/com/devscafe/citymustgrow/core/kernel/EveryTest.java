package com.devscafe.citymustgrow.core.kernel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class EveryTest {

    @Test
    void runs_the_work_once_every_n_calls_starting_with_the_first() {
        var runs = new AtomicInteger();
        Runnable job = Every.calls(3, runs::incrementAndGet);

        for (int i = 0; i < 7; i++) {
            job.run();
        }

        assertThat(runs).hasValue(3); // calls 1, 4, 7
    }

    @Test
    void period_must_be_positive() {
        assertThatThrownBy(() -> Every.calls(0, () -> { })).isInstanceOf(IllegalArgumentException.class);
    }
}
