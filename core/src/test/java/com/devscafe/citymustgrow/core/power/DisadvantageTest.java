package com.devscafe.citymustgrow.core.power;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import org.junit.jupiter.api.Test;

/** The power comparison (decision bandidos-e-desvantagem §2), with the numbers the decision quotes. */
class DisadvantageTest {

    static final Fighter BARE_PLAYER = new Fighter(20, 0, 1, 1);
    static final Fighter IRON_PLAYER = new Fighter(20, 15, 6, 1);
    static final Fighter LOOTER = new Fighter(16, 4, 4, 1);
    static final Fighter FOOTMAN = new Fighter(24, 12, 7, 1);

    @Test
    void a_fighters_might_is_the_root_of_what_they_take_times_what_they_deal() {
        assertThat(BARE_PLAYER.might()).isCloseTo(4.47, within(0.01));
        assertThat(IRON_PLAYER.might()).isCloseTo(17.32, within(0.01));
        assertThat(LOOTER.might()).isCloseTo(8.73, within(0.01));
        assertThat(FOOTMAN.might()).isCloseTo(17.97, within(0.01));
    }

    @Test
    void armour_saves_four_in_a_hundred_a_point_and_never_more_than_four_fifths() {
        assertThat(new Fighter(20, 10, 1, 1).effectiveHealth()).isCloseTo(20 / 0.6, within(1e-9));
        assertThat(new Fighter(20, 20, 1, 1).effectiveHealth()).isCloseTo(100, within(1e-9));
        assertThat(new Fighter(20, 30, 1, 1).effectiveHealth()).isCloseTo(100, within(1e-9));
    }

    @Test
    void the_wounded_and_the_skilled_count_as_they_are() {
        assertThat(new Fighter(5, 0, 4, 1).might()).isLessThan(new Fighter(20, 0, 4, 1).might());
        assertThat(new Fighter(20, 0, 4, 1.5).might()).isCloseTo(1.5 * new Fighter(20, 0, 4, 1).might(), within(1e-9));
        assertThat(new Fighter(0, 10, 4, 1).might()).isZero();
    }

    @Test
    void a_fighter_is_never_negative() {
        assertThatThrownBy(() -> new Fighter(-1, 0, 1, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Fighter(1, -1, 1, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Fighter(1, 0, -1, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Fighter(1, 0, 1, -1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Fighter(Double.NaN, 0, 1, 1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void numbers_count_squared() {
        var one = Strength.of(List.of(LOOTER));
        var two = Strength.of(List.of(LOOTER, LOOTER));
        assertThat(two.value()).isCloseTo(4 * one.value(), within(1e-9));
        assertThat(two.count()).isEqualTo(2);
        assertThat(two.meanMight()).isCloseTo(LOOTER.might(), within(1e-9));
        assertThat(Strength.NONE.value()).isZero();
        assertThat(Strength.NONE.meanMight()).isZero();
    }

    @Test
    void twice_the_strength_is_one_of_disadvantage() {
        var us = Strength.of(List.of(LOOTER));
        var them = Strength.of(List.of(LOOTER, LOOTER));
        // Two against one: four times the strength, two of disadvantage.
        assertThat(Disadvantage.of(us, them)).isCloseTo(2, within(1e-9));
        assertThat(Disadvantage.of(them, us)).isCloseTo(-2, within(1e-9));
        assertThat(Disadvantage.of(us, us)).isZero();
    }

    @Test
    void empty_sides_are_lost_or_won_and_both_empty_is_even() {
        var some = Strength.of(List.of(LOOTER));
        assertThat(Disadvantage.of(Strength.NONE, some)).isEqualTo(Disadvantage.LIMIT);
        assertThat(Disadvantage.of(some, Strength.NONE)).isEqualTo(-Disadvantage.LIMIT);
        assertThat(Disadvantage.of(Strength.NONE, Strength.NONE)).isZero();
        assertThat(Disadvantage.of(Strength.of(List.of(new Fighter(0, 0, 0, 1))), some)).isEqualTo(Disadvantage.LIMIT);
    }

    @Test
    void it_never_runs_past_its_limit() {
        var army = Strength.of(java.util.Collections.nCopies(500, FOOTMAN));
        var one = Strength.of(List.of(new Fighter(1, 0, 0.1, 1)));
        assertThat(Disadvantage.of(one, army)).isEqualTo(Disadvantage.LIMIT);
        assertThat(Disadvantage.of(army, one)).isEqualTo(-Disadvantage.LIMIT);
    }

    @Test
    void the_decisions_examples() {
        var band = Strength.of(List.of(LOOTER, LOOTER, LOOTER));
        // A lone player is weaker than three looters whatever they wear; four mercenaries turn it round.
        assertThat(Disadvantage.of(Strength.of(List.of(IRON_PLAYER)), band)).isCloseTo(2.18, within(0.01));
        assertThat(Disadvantage.of(Strength.of(List.of(IRON_PLAYER, FOOTMAN)), band)).isCloseTo(0.15, within(0.01));
        assertThat(Disadvantage.of(Strength.of(List.of(IRON_PLAYER, FOOTMAN, FOOTMAN, FOOTMAN, FOOTMAN)), band))
                .isCloseTo(-2.51, within(0.01));
    }

    @Test
    void temptation_grows_with_the_worth_carried_up_to_one() {
        assertThat(Valuables.NONE.temptation()).isZero();
        assertThat(new Valuables(64, 0, 0, 0, 0, 0).temptation()).isCloseTo(0.5, within(1e-9));
        assertThat(new Valuables(192, 0, 0, 0, 0, 0).temptation()).isCloseTo(1, within(1e-9));
        assertThat(new Valuables(5000, 0, 0, 0, 0, 0).temptation()).isEqualTo(Valuables.TEMPTATION_CAP);
        assertThat(Valuables.TEMPTATION_CAP).isEqualTo(1.0);
    }

    @Test
    void what_each_valuable_is_worth() {
        assertThat(new Valuables(1, 0, 0, 0, 0, 0).worth()).isEqualTo(1);
        assertThat(new Valuables(0, 1, 0, 0, 0, 0).worth()).isEqualTo(4);
        assertThat(new Valuables(0, 0, 1, 0, 0, 0).worth()).isEqualTo(16);
        assertThat(new Valuables(0, 0, 0, 1, 0, 0).worth()).isEqualTo(12);
        assertThat(new Valuables(0, 0, 0, 0, 1, 0).worth()).isEqualTo(16);
        assertThat(new Valuables(0, 0, 0, 0, 0, 1).worth()).isEqualTo(8);
        assertThat(new Valuables(1, 1, 1, 1, 1, 1).plus(new Valuables(1, 0, 0, 0, 0, 0)).emeralds()).isEqualTo(2);
        assertThatThrownBy(() -> new Valuables(-1, 0, 0, 0, 0, 0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void the_attackers_stance() {
        assertThat(Stance.of(-1.5, 0)).isEqualTo(Stance.DEMAND);
        assertThat(Stance.of(-1, 0)).isEqualTo(Stance.DEMAND);
        assertThat(Stance.of(-0.5, 0)).isEqualTo(Stance.ATTACK);
        assertThat(Stance.of(0, 0)).isEqualTo(Stance.ATTACK);
        assertThat(Stance.of(0.1, 0)).isEqualTo(Stance.FLEE);
        // A full purse tempts them to attack a party up to twice as strong.
        assertThat(Stance.of(0.9, 1)).isEqualTo(Stance.ATTACK);
        assertThat(Stance.of(1.1, 1)).isEqualTo(Stance.FLEE);
    }

    @Test
    void in_a_fight_they_break_only_past_half_a_point_more() {
        assertThat(Stance.holds(0.4, 0)).isTrue();
        assertThat(Stance.holds(0.5, 0)).isTrue();
        assertThat(Stance.holds(0.6, 0)).isFalse();
        assertThat(Stance.holds(1.4, 1)).isTrue();
        assertThat(Stance.holds(1.6, 1)).isFalse();
    }
}
