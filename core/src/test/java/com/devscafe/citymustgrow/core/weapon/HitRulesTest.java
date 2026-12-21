package com.devscafe.citymustgrow.core.weapon;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

/** The three kinds of hit against armour (decision forja-e-armas, section 3). */
class HitRulesTest {

    private static final HitRules RULES = HitRules.DEFAULTS;

    @Test
    void a_cut_gets_nothing_and_nobody_gets_anything_against_bare_skin() {
        assertThat(RULES.bonus(DamageKind.CUT, 7, 20, 8)).isZero();
        assertThat(RULES.bonus(DamageKind.PIERCE, 7, 0, 0)).isZero();
        assertThat(RULES.bonus(DamageKind.BLUNT, 7, 0, 0)).isZero();
    }

    @Test
    void the_bonus_makes_the_whole_armour_let_through_what_the_lessened_armour_would() {
        for (var kind : new DamageKind[]{DamageKind.PIERCE, DamageKind.BLUNT}) {
            for (double armour : new double[]{4, 10, 15, 20}) {
                for (double toughness : new double[]{0, 8}) {
                    double damage = 7;
                    double bonus = RULES.bonus(kind, damage, armour, toughness);
                    double wanted = HitRules.afterArmour(damage, armour * (1 - RULES.armourIgnored(kind)), toughness);

                    assertThat(bonus).isPositive();
                    assertThat(HitRules.afterArmour(damage + bonus, armour, toughness)).isCloseTo(wanted, within(0.01));
                }
            }
        }
    }

    @Test
    void a_blow_ignores_more_armour_than_a_thrust() {
        assertThat(RULES.bonus(DamageKind.BLUNT, 7, 20, 0)).isGreaterThan(RULES.bonus(DamageKind.PIERCE, 7, 20, 0));
        assertThat(RULES.bluntDamage()).isLessThan(1);
        assertThat(RULES.axeShieldDamage()).isEqualTo(2.0);
    }
}
