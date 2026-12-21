package com.devscafe.citymustgrow.client.arms;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.protocol.ArmsView;
import org.junit.jupiter.api.Test;

class ArmsWordsTest {

    private static ArmsView.Bonus bonus(String effect, ArmsView.Unit unit, int value) {
        return new ArmsView.Bonus(effect, unit, value);
    }

    @Test
    void aChangeHasItsSignAndAShareHasNone() {
        assertThat(ArmsWords.amount(bonus("attack_speed", ArmsView.Unit.PERCENT, 5))).isEqualTo("+5%");
        assertThat(ArmsWords.amount(bonus("attack_speed", ArmsView.Unit.PERCENT, -10))).isEqualTo("-10%");
        assertThat(ArmsWords.amount(bonus("armor", ArmsView.Unit.POINTS, 3))).isEqualTo("+3");
        assertThat(ArmsWords.amount(bonus("off_hand_share", ArmsView.Unit.PERCENT, 40))).isEqualTo("40%");
        assertThat(ArmsWords.amount(bonus("melee_damage", ArmsView.Unit.PERCENT, 0))).isEqualTo("0%");
    }

    @Test
    void theToneFollowsTheSign() {
        assertThat(ArmsWords.sign(bonus("attack_speed", ArmsView.Unit.PERCENT, -10))).isEqualTo(-1);
        assertThat(ArmsWords.sign(bonus("armor", ArmsView.Unit.POINTS, 0))).isZero();
        assertThat(ArmsWords.sign(bonus("armor", ArmsView.Unit.POINTS, 2))).isEqualTo(1);
    }
}
