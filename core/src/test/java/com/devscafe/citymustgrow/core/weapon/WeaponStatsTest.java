package com.devscafe.citymustgrow.core.weapon;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** What a recipe comes to, and what follows from it. */
class WeaponStatsTest {

    private static WeaponStats stats(Hold hold, DamageKind damage) {
        return new WeaponStats(6.5, 1.2, 1.0, 1600, 210, 44.8, 360, damage, hold);
    }

    @Test
    void a_pole_weapon_that_thrusts_is_levelled_for_the_charge() {
        assertThat(stats(Hold.POLE, DamageKind.PIERCE).levelled()).isTrue();
    }

    @Test
    void what_cuts_or_crushes_on_a_pole_and_what_thrusts_in_the_hand_are_not() {
        for (var hold : Hold.values()) {
            for (var damage : DamageKind.values()) {
                if (hold == Hold.POLE && damage == DamageKind.PIERCE) {
                    continue;
                }
                assertThat(stats(hold, damage).levelled()).as("%s that deals %s", hold, damage).isFalse();
            }
        }
    }
}
