package com.devscafe.citymustgrow.core.arms;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.progression.XpCurve;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ArmsTest {

    private static Arms at(Proficiency proficiency, int level) {
        return new Arms(Map.of(proficiency, XpCurve.threshold(level) * 100));
    }

    @Test
    void aBlowTeachesAPointAPointOfDamageAndAKillTen() {
        var practised = Arms.NEW.practise(Proficiency.POLEARM, Drilling.HIT, 7);
        assertThat(practised.arms().xp(Proficiency.POLEARM)).isEqualTo(7);
        assertThat(practised.arms().xp(Proficiency.ONE_HANDED)).isZero();
        assertThat(practised.raised()).isEmpty();
        var killed = practised.arms().practise(Proficiency.POLEARM, Drilling.KILL, 1).arms();
        assertThat(killed.xp(Proficiency.POLEARM)).isEqualTo(17);
        assertThat(killed.practise(Proficiency.SHIELD, Drilling.BLOCKED, 5).arms().xp(Proficiency.SHIELD)).isEqualTo(5);
    }

    @Test
    void levelsFollowTheSheetsCurveAndARiseIsTold() {
        var practised = Arms.NEW.practise(Proficiency.BOW, Drilling.HIT, XpCurve.threshold(2));
        assertThat(practised.arms().level(Proficiency.BOW)).isEqualTo(2);
        assertThat(practised.raised()).contains(Proficiency.BOW);
        assertThat(practised.arms().progress(Proficiency.BOW).level()).isEqualTo(2);
    }

    @Test
    void nothingPractisedChangesNothing() {
        var practised = Arms.NEW.practise(Proficiency.BOW, Drilling.HIT, 0);
        assertThat(practised.arms()).isEqualTo(Arms.NEW);
        assertThat(Arms.NEW.practise(Proficiency.BOW, Drilling.HIT, -3).arms()).isEqualTo(Arms.NEW);
    }

    @Test
    void theEffectsOfAStanceAreTheGainsOfWhatItDrillsAtTheirLevels() {
        var arms = new Arms(Map.of(Proficiency.ONE_HANDED, XpCurve.threshold(10) * 100, Proficiency.SHIELD, XpCurve.threshold(20) * 100));
        var effects = arms.effects(Hands.stance(Hold.of(Proficiency.ONE_HANDED, Grip.ONE_HAND), Hold.of(Proficiency.SHIELD, Grip.SHIELD)));
        assertThat(effects).containsEntry(ArmsEffect.ATTACK_SPEED, 5).containsEntry(ArmsEffect.MELEE_DAMAGE, 5)
                .containsEntry(ArmsEffect.OFF_HAND_SHARE, 55).containsEntry(ArmsEffect.ARMOR, 3)
                .containsEntry(ArmsEffect.KNOCKBACK_RESISTANCE, 30);
    }

    @Test
    void anEncumberedNoviceIsSlowerStill() {
        var effects = Arms.NEW.effects(Hands.stance(Hold.of(Proficiency.TWO_HANDED, Grip.TWO_HANDS), Hold.ITEM));
        assertThat(effects).containsEntry(ArmsEffect.ATTACK_SPEED, -40).containsEntry(ArmsEffect.MELEE_DAMAGE, -20);
        assertThat(at(Proficiency.TWO_HANDED, 20).effects(Hands.stance(Hold.of(Proficiency.TWO_HANDED, Grip.TWO_HANDS), Hold.EMPTY)))
                .containsEntry(ArmsEffect.ATTACK_SPEED, 10).containsEntry(ArmsEffect.MELEE_DAMAGE, 15);
    }

    @Test
    void zeroEffectsAreLeftOutAndEmptyHandsGiveNothing() {
        assertThat(Arms.NEW.effects(Hands.stance(Hold.EMPTY, Hold.EMPTY))).isEmpty();
        assertThat(Arms.NEW.effects(Hands.stance(Hold.of(Proficiency.BOW, Grip.RANGED), Hold.EMPTY))).isEmpty();
    }

    @Test
    void oneProficiencysValueIsReadOnItsOwn() {
        assertThat(at(Proficiency.CROSSBOW, 20).value(Proficiency.CROSSBOW, ArmsEffect.PROJECTILE_SPEED)).isEqualTo(10);
        assertThat(at(Proficiency.CROSSBOW, 20).value(Proficiency.BOW, ArmsEffect.PROJECTILE_SPEED)).isZero();
    }

    @Test
    void zeroXpIsNotKeptAndTheOrderIsTheProficiencies() {
        var arms = new Arms(Map.of(Proficiency.THROWING, 5L, Proficiency.ONE_HANDED, 0L, Proficiency.BOW, 3L));
        assertThat(List.copyOf(arms.centiXp().keySet())).containsExactly(Proficiency.BOW, Proficiency.THROWING);
    }
}
