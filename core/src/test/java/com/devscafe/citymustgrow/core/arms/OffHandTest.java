package com.devscafe.citymustgrow.core.arms;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class OffHandTest {

    @Test
    void theIntervalIsOneAttackOfTheOffHandWeapon() {
        assertThat(OffHand.interval(1.6)).isEqualTo(13);
        assertThat(OffHand.interval(2.0)).isEqualTo(10);
        assertThat(OffHand.interval(4.0)).isEqualTo(5);
        assertThat(OffHand.interval(0)).isEqualTo(OffHand.SLOWEST);
        assertThat(OffHand.interval(100)).isEqualTo(1);
    }

    @Test
    void aStrikeWaitsItsInterval() {
        assertThat(OffHand.ready(Long.MIN_VALUE, 0, 13)).isTrue();
        assertThat(OffHand.ready(100, 112, 13)).isFalse();
        assertThat(OffHand.ready(100, 113, 13)).isTrue();
    }

    @Test
    void theDamageIsTheShareOfTheWeapons() {
        assertThat(OffHand.damage(6, 40)).isEqualTo(2.4f);
        assertThat(OffHand.damage(4, 70)).isEqualTo(2.8f);
        assertThat(OffHand.damage(6, 0)).isZero();
    }
}
