package com.devscafe.citymustgrow.common.formation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** What standing orders ask of a body lasts until the tick it was given for, and no longer. */
class DrillTest {

    @Test
    void each_order_lasts_through_its_tick_and_ends_after_it() {
        var drill = new Drill();
        assertThat(drill.holdsFire(0)).isFalse();
        assertThat(drill.inShieldWall(0)).isFalse();
        assertThat(drill.onFoot(0)).isFalse();
        assertThat(drill.eyesFront(0)).isFalse();
        drill.holdFireUntil(100);
        drill.shieldWallUntil(100);
        drill.onFootUntil(100);
        drill.eyesFrontUntil(100);
        assertThat(drill.holdsFire(100)).isTrue();
        assertThat(drill.inShieldWall(100)).isTrue();
        assertThat(drill.onFoot(100)).isTrue();
        assertThat(drill.eyesFront(100)).isTrue();
        assertThat(drill.holdsFire(101)).isFalse();
        assertThat(drill.inShieldWall(101)).isFalse();
        assertThat(drill.onFoot(101)).isFalse();
        assertThat(drill.eyesFront(101)).isFalse();
    }

    @Test
    void a_man_keeping_a_post_takes_on_only_foes_near_it() {
        var drill = new Drill();
        assertThat(drill.mayEngage(500, 500, 0)).as("no post: any foe").isTrue();
        drill.postUntil(10, 20, 100);
        assertThat(drill.mayEngage(10 + Drill.REACH, 20, 50)).isTrue();
        assertThat(drill.mayEngage(10, 20 - Drill.REACH - 0.01, 50)).isFalse();
        assertThat(drill.mayEngage(17, 27, 50)).isTrue();
        assertThat(drill.mayEngage(18, 28, 50)).isFalse();
        assertThat(drill.mayEngage(500, 500, 101)).as("the post given up: any foe again").isTrue();
    }
}
