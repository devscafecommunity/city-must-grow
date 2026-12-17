package com.devscafe.citymustgrow.common.work;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class IronToolsTest {

    @Test
    void an_iron_tool_brings_half_as_much_again_rounded_up() {
        assertThat(IronTools.more(16)).isEqualTo(24);
        assertThat(IronTools.more(1)).isEqualTo(2);
        assertThat(IronTools.more(3)).isEqualTo(5);
        assertThat(IronTools.more(0)).isZero();
    }
}
