package com.devscafe.citymustgrow.core.trade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class OrderLimiterTest {

    private static final TraderId ALEX = new TraderId(new UUID(1, 1));
    private static final TraderId SAM = new TraderId(new UUID(2, 2));

    private final OrderLimiter limiter = new OrderLimiter(new OrderLimiter.Rate(3, 20));

    @Test
    void allows_up_to_the_rate_then_refuses_within_the_window() {
        assertThat(limiter.allow(ALEX, 0)).isTrue();
        assertThat(limiter.allow(ALEX, 1)).isTrue();
        assertThat(limiter.allow(ALEX, 2)).isTrue();
        assertThat(limiter.allow(ALEX, 3)).isFalse();
        assertThat(limiter.allow(ALEX, 19)).isFalse();
    }

    @Test
    void allows_again_once_the_window_has_passed() {
        limiter.allow(ALEX, 0);
        limiter.allow(ALEX, 1);
        limiter.allow(ALEX, 2);

        assertThat(limiter.allow(ALEX, 20)).isTrue();
    }

    @Test
    void each_trader_has_their_own_budget() {
        for (int i = 0; i < 3; i++) {
            limiter.allow(ALEX, 0);
        }

        assertThat(limiter.allow(ALEX, 0)).isFalse();
        assertThat(limiter.allow(SAM, 0)).isTrue();
    }

    @Test
    void forgetting_a_trader_resets_their_budget() {
        for (int i = 0; i < 3; i++) {
            limiter.allow(ALEX, 0);
        }
        limiter.forget(ALEX);

        assertThat(limiter.allow(ALEX, 1)).isTrue();
    }

    @Test
    void a_rate_must_allow_something() {
        assertThatThrownBy(() -> new OrderLimiter.Rate(0, 20)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new OrderLimiter.Rate(1, 0)).isInstanceOf(IllegalArgumentException.class);
    }
}
