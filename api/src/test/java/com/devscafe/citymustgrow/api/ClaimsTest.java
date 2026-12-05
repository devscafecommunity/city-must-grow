package com.devscafe.citymustgrow.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class ClaimsTest {

    private static final ClaimArea HERE = ClaimArea.block("minecraft:overworld", 1, 64, 1);

    @Test
    void everything_is_allowed_when_nobody_has_registered_a_check() {
        assertThat(Claims.allowed(ClaimKind.FELL_TREE, HERE)).isTrue();
    }

    @Test
    void one_refusing_check_cancels_the_action_until_it_is_removed() {
        ClaimCheck noFelling = (kind, area) -> kind != ClaimKind.FELL_TREE;
        Claims.register(noFelling);
        try {
            assertThat(Claims.allowed(ClaimKind.FELL_TREE, HERE)).isFalse();
            assertThat(Claims.allowed(ClaimKind.HARVEST_CROP, HERE)).isTrue();
        } finally {
            Claims.unregister(noFelling);
        }
        assertThat(Claims.allowed(ClaimKind.FELL_TREE, HERE)).isTrue();
    }

    @Test
    void an_area_needs_ordered_corners() {
        assertThatThrownBy(() -> new ClaimArea("minecraft:overworld", 5, 0, 0, 1, 0, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
