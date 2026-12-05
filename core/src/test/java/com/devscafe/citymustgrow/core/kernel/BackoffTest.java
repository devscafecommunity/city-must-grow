package com.devscafe.citymustgrow.core.kernel;

import static org.assertj.core.api.Assertions.assertThat;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.LongRange;
import org.junit.jupiter.api.Test;

class BackoffTest {

    private static final long BASE = 2_000_000;
    private static final long PERIOD = 50_000_000;

    @Test
    void a_healthy_server_gives_the_mod_its_whole_budget() {
        assertThat(Backoff.budget(BASE, 10_000_000, PERIOD)).isEqualTo(BASE);
        assertThat(Backoff.budget(BASE, 25_000_000, PERIOD)).isEqualTo(BASE);
    }

    @Test
    void a_struggling_server_takes_the_budget_back_down_to_a_floor() {
        assertThat(Backoff.budget(BASE, 37_500_000, PERIOD)).isLessThan(BASE).isGreaterThan(BASE / 10);
        assertThat(Backoff.budget(BASE, PERIOD, PERIOD)).isEqualTo(BASE / 10);
        assertThat(Backoff.budget(BASE, 400_000_000, PERIOD)).isEqualTo(BASE / 10);
    }

    @Test
    void the_budget_follows_the_tick_rate_so_a_faster_game_is_judged_by_its_own_period() {
        // 4 ms per tick is fine at 20 ticks/s, and the end of the road at 250 ticks/s.
        assertThat(Backoff.budget(BASE, 4_000_000, PERIOD)).isEqualTo(BASE);
        assertThat(Backoff.budget(BASE, 4_000_000, 4_000_000)).isEqualTo(BASE / 10);
    }

    @Test
    void no_budget_and_no_period_are_left_alone() {
        assertThat(Backoff.budget(Long.MAX_VALUE, 900_000_000, PERIOD)).isEqualTo(Long.MAX_VALUE);
        assertThat(Backoff.budget(BASE, 900_000_000, 0)).isEqualTo(BASE);
    }

    @Property
    void slower_ticks_never_give_the_mod_more_time(@ForAll @LongRange(min = 0, max = 200_000_000) long slower,
                                                   @ForAll @LongRange(min = 0, max = 200_000_000) long faster) {
        long lo = Math.min(slower, faster);
        long hi = Math.max(slower, faster);

        assertThat(Backoff.budget(BASE, hi, PERIOD)).isLessThanOrEqualTo(Backoff.budget(BASE, lo, PERIOD));
        assertThat(Backoff.budget(BASE, hi, PERIOD)).isBetween(BASE / 10, BASE);
    }
}
