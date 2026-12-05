package com.devscafe.citymustgrow.core.contract;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class ContractPacingTest {

    @Test
    void a_contract_is_due_once_per_interval_at_its_own_phase() {
        var pacing = new ContractPacing(1_000, 24, 8);

        long due = java.util.stream.LongStream.range(0, 10_000).filter(time -> pacing.due(time, 250)).count();

        assertThat(due).isEqualTo(10);
        assertThat(pacing.due(750, 250)).isTrue();
        assertThat(pacing.due(751, 250)).isFalse();
    }

    @Test
    void the_default_pace_is_24_trades_a_day() {
        assertThat(ContractPacing.DEFAULT.dailyTrades()).isEqualTo(24);
        assertThat(24_000 / ContractPacing.DEFAULT.intervalTicks()).isEqualTo(24);
    }

    @Test
    void values_must_be_positive() {
        assertThatThrownBy(() -> new ContractPacing(0, 1, 1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void daily_caps_run_out_and_a_new_day_starts_again() {
        var caps = new DailyCaps<String>();

        assertThat(caps.tryUse("a", 5, 2)).isTrue();
        assertThat(caps.tryUse("a", 5, 2)).isTrue();
        assertThat(caps.tryUse("a", 5, 2)).isFalse();
        assertThat(caps.tryUse("b", 5, 2)).isTrue();
        assertThat(caps.tryUse("a", 6, 2)).isTrue();
        caps.refund("a", 6);
        assertThat(caps.used("a", 6)).isZero();
    }
}
