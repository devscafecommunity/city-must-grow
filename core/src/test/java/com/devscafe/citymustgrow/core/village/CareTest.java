package com.devscafe.citymustgrow.core.village;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CareTest {

    @Test
    void mornings_run_from_sunrise_every_day() {
        assertThat(Care.isMorning(0)).isTrue();
        assertThat(Care.isMorning(3_999)).isTrue();
        assertThat(Care.isMorning(4_000)).isFalse();
        assertThat(Care.isMorning(18_000)).isFalse();
        assertThat(Care.isMorning(24_000 * 5 + 1_000)).isTrue();
    }

    @Test
    void only_a_worn_golem_or_a_wounded_villager_is_cared_for() {
        assertThat(Care.needsRepair(100, 100)).isFalse();
        assertThat(Care.needsRepair(95, 100)).isFalse();
        assertThat(Care.needsRepair(80, 100)).isTrue();
        assertThat(Care.isWounded(20, 20)).isFalse();
        assertThat(Care.isWounded(19, 20)).isFalse();
        assertThat(Care.isWounded(15, 20)).isTrue();
    }

    @Test
    void once_a_day() {
        assertThat(Care.due(-1, 0)).isTrue();
        assertThat(Care.due(3, 3)).isFalse();
        assertThat(Care.due(3, 4)).isTrue();
    }

    @Test
    void a_golem_is_mended_whole_an_ingot_per_25_health() {
        assertThat(Care.ingotsToMend(60, 100)).isEqualTo(2);
        assertThat(Care.ingotsToMend(75, 100)).isEqualTo(1);
        assertThat(Care.ingotsToMend(1, 100)).isEqualTo(4);
        assertThat(Care.ingotsToMend(100, 100)).isZero();
    }
}
