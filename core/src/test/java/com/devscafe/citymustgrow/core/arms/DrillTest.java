package com.devscafe.citymustgrow.core.arms;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

/** The table of decision armas-e-maos §4, read literally: level 0, 10 and 20 of each line. */
class DrillTest {

    private static void row(Proficiency proficiency, ArmsEffect effect, int zero, int ten, int twenty) {
        assertThat(Drill.value(proficiency, effect, 0)).as("%s %s at 0", proficiency, effect).isEqualTo(zero);
        assertThat(Drill.value(proficiency, effect, 10)).as("%s %s at 10", proficiency, effect).isEqualTo(ten);
        assertThat(Drill.value(proficiency, effect, 20)).as("%s %s at 20", proficiency, effect).isEqualTo(twenty);
    }

    @Test
    void theTableOfTheDecision() {
        row(Proficiency.ONE_HANDED, ArmsEffect.ATTACK_SPEED, 0, 5, 10);
        row(Proficiency.ONE_HANDED, ArmsEffect.MELEE_DAMAGE, 0, 5, 10);
        row(Proficiency.ONE_HANDED, ArmsEffect.OFF_HAND_SHARE, 40, 55, 70);
        row(Proficiency.TWO_HANDED, ArmsEffect.ATTACK_SPEED, -10, 0, 10);
        row(Proficiency.TWO_HANDED, ArmsEffect.MELEE_DAMAGE, 0, 7, 15);
        row(Proficiency.POLEARM, ArmsEffect.ATTACK_SPEED, -10, 0, 10);
        row(Proficiency.POLEARM, ArmsEffect.MELEE_DAMAGE, 0, 5, 10);
        row(Proficiency.POLEARM, ArmsEffect.KNOCKBACK_RESISTANCE, 0, 10, 20);
        row(Proficiency.SHIELD, ArmsEffect.ARMOR, 0, 1, 3);
        row(Proficiency.SHIELD, ArmsEffect.KNOCKBACK_RESISTANCE, 0, 15, 30);
        row(Proficiency.BOW, ArmsEffect.PROJECTILE_SPEED, 0, 7, 15);
        row(Proficiency.CROSSBOW, ArmsEffect.PROJECTILE_SPEED, 0, 5, 10);
        row(Proficiency.THROWING, ArmsEffect.PROJECTILE_SPEED, 0, 10, 20);
    }

    @Test
    void aNoviceIsSlowWithHeavyWeaponsAndRoundsDown() {
        assertThat(Drill.value(Proficiency.TWO_HANDED, ArmsEffect.ATTACK_SPEED, 1)).isEqualTo(-9);
        assertThat(Drill.value(Proficiency.TWO_HANDED, ArmsEffect.MELEE_DAMAGE, 1)).isZero();
        assertThat(Drill.value(Proficiency.SHIELD, ArmsEffect.ARMOR, 7)).isEqualTo(1);
    }

    @Test
    void anEffectAProficiencyDoesNotGiveIsWorthNothing() {
        assertThat(Drill.value(Proficiency.BOW, ArmsEffect.MELEE_DAMAGE, 20)).isZero();
        assertThat(Drill.gains(Proficiency.CROSSBOW)).hasSize(1);
    }

    @Test
    void everyProficiencyGivesSomething() {
        for (var proficiency : Proficiency.values()) {
            assertThat(Drill.gains(proficiency)).as("%s", proficiency).isNotEmpty();
        }
    }

    @Test
    void encumbranceCostsAThirdOfTheSpeedAndAFifthOfTheDamage() {
        assertThat(Drill.ENCUMBERED).isEqualTo(Map.of(ArmsEffect.ATTACK_SPEED, -30, ArmsEffect.MELEE_DAMAGE, -20));
    }
}
