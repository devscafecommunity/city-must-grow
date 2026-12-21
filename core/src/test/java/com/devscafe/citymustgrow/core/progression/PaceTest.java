package com.devscafe.citymustgrow.core.progression;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PaceTest {

    @Test
    void every_hundred_percent_carried_is_one_step_more() {
        var pace = new Pace();
        assertThat(pace.extra(25)).isZero();
        assertThat(pace.extra(25)).isZero();
        assertThat(pace.extra(25)).isZero();
        assertThat(pace.extra(25)).isEqualTo(1);
        assertThat(pace.extra(250)).isEqualTo(2);
        assertThat(pace.extra(50)).isEqualTo(1);
    }

    @Test
    void no_bonus_or_a_negative_one_never_takes_steps_away() {
        var pace = new Pace();
        assertThat(pace.extra(0)).isZero();
        assertThat(pace.extra(-80)).isZero();
        assertThat(pace.extra(100)).isEqualTo(1);
    }

    @Test
    void the_most_the_perks_give_is_double_speed() {
        var pace = new Pace();
        int steps = 0;
        int best = PerkTree.DEFAULT.of(Skill.ENGINEERING, 0).stream().mapToInt(p -> p.value(Effect.WORK_SPEED)).max().orElse(0)
                + PerkTree.DEFAULT.of(Skill.ENGINEERING, 1).stream().mapToInt(p -> p.value(Effect.WORK_SPEED)).max().orElse(0)
                + PerkTree.DEFAULT.of(Skill.ENGINEERING, 2).stream().mapToInt(p -> p.value(Effect.WORK_SPEED)).max().orElse(0);
        for (int i = 0; i < 40; i++) {
            steps += pace.extra(best);
        }
        assertThat(steps).isEqualTo(40);
    }
}
