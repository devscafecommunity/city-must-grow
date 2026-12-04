package com.devscafe.citymustgrow.client;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ClientSupportTest {

    @Test
    void clamp_keeps_a_value_within_its_bounds() {
        assertThat(ClientSupport.clamp(5, 0, 10)).isEqualTo(5);
        assertThat(ClientSupport.clamp(-5, 0, 10)).isEqualTo(0);
        assertThat(ClientSupport.clamp(50, 0, 10)).isEqualTo(10);
    }
}
