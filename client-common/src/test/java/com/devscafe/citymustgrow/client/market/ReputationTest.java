package com.devscafe.citymustgrow.client.market;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ReputationTest {

    @Test
    void multipliers_read_like_people_say_them() {
        assertThat(Reputation.times(100)).isEqualTo("1");
        assertThat(Reputation.times(200)).isEqualTo("2");
        assertThat(Reputation.times(250)).isEqualTo("2.5");
        assertThat(Reputation.times(167)).isEqualTo("1.7");
        assertThat(Reputation.times(300)).isEqualTo("3");
    }
}
