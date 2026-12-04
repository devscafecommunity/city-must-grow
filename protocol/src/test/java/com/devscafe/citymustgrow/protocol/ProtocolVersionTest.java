package com.devscafe.citymustgrow.protocol;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ProtocolVersionTest {

    @Test
    void the_current_version_is_a_positive_number_bumped_by_hand() {
        assertThat(ProtocolVersion.CURRENT).isPositive();
    }
}
