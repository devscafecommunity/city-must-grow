package com.devscafe.citymustgrow.core.arms;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class HandsTest {

    private static final Hold SWORD = Hold.of(Proficiency.ONE_HANDED, Grip.ONE_HAND);
    private static final Hold LONGSWORD = Hold.of(Proficiency.TWO_HANDED, Grip.TWO_HANDS);
    private static final Hold PIKE = Hold.of(Proficiency.POLEARM, Grip.TWO_HANDS);
    private static final Hold SHIELD = Hold.of(Proficiency.SHIELD, Grip.SHIELD);
    private static final Hold BOW = Hold.of(Proficiency.BOW, Grip.RANGED);

    @Test
    void aOneHandedWeaponInEachHandStrikesWithTheOffHand() {
        var stance = Hands.stance(SWORD, SWORD);
        assertThat(stance.offHandStrike()).isTrue();
        assertThat(stance.encumbered()).isFalse();
        assertThat(stance.drilled()).containsExactly(Proficiency.ONE_HANDED);
    }

    @Test
    void aSwordAndAShieldDrillBothAndTheShieldBlocks() {
        var stance = Hands.stance(SWORD, SHIELD);
        assertThat(stance.offHandStrike()).isFalse();
        assertThat(stance.shieldBlocks()).isTrue();
        assertThat(stance.drilled()).containsExactly(Proficiency.ONE_HANDED, Proficiency.SHIELD);
    }

    @Test
    void aTwoHandedWeaponWithAnythingInTheOffHandIsEncumberedAndItsShieldDoesNotBlock() {
        for (var off : List.of(SWORD, SHIELD, Hold.ITEM)) {
            var stance = Hands.stance(LONGSWORD, off);
            assertThat(stance.encumbered()).as("longsword with %s", off).isTrue();
            assertThat(stance.offHandStrike()).isFalse();
            assertThat(stance.shieldBlocks()).isFalse();
            assertThat(stance.drilled()).containsExactly(Proficiency.TWO_HANDED);
        }
        assertThat(Hands.stance(PIKE, Hold.EMPTY).encumbered()).isFalse();
        assertThat(Hands.stance(PIKE, Hold.EMPTY).drilled()).containsExactly(Proficiency.POLEARM);
    }

    @Test
    void aShieldAloneOrWithATorchStillBlocksAndABowKeepsTheVanillaHands() {
        assertThat(Hands.stance(Hold.EMPTY, SHIELD).drilled()).containsExactly(Proficiency.SHIELD);
        assertThat(Hands.stance(Hold.ITEM, SHIELD).shieldBlocks()).isTrue();
        var archer = Hands.stance(BOW, SHIELD);
        assertThat(archer.encumbered()).isFalse();
        assertThat(archer.shieldBlocks()).isTrue();
        assertThat(archer.drilled()).containsExactly(Proficiency.BOW, Proficiency.SHIELD);
        assertThat(Hands.stance(SWORD, BOW).offHandStrike()).isFalse();
    }

    @Test
    void emptyHandsDrillNothing() {
        var stance = Hands.stance(Hold.EMPTY, Hold.EMPTY);
        assertThat(stance.drilled()).isEmpty();
        assertThat(stance.offHandStrike() || stance.encumbered() || stance.shieldBlocks()).isFalse();
    }
}
