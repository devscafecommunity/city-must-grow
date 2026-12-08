package com.devscafe.citymustgrow.core.work;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.defense.Walls;
import com.devscafe.citymustgrow.core.village.Land;
import org.junit.jupiter.api.Test;

class BuilderLeashTest {

    private static double squared(double blocks) {
        return blocks * blocks;
    }

    @Test
    void a_builder_walking_to_a_lamp_post_past_the_old_leash_is_left_to_it() {
        // Third playtest: posts 72 to 80 blocks from the center, the builder brought back at 64.
        assertThat(BuilderLeash.strayed(squared(72.6), false)).isFalse();
        assertThat(BuilderLeash.strayed(squared(79.3), false)).isFalse();
    }

    @Test
    void the_leash_holds_the_whole_land_and_the_wall_round_it() {
        double farthestWork = Land.MAX_REACH + Land.REACH + Walls.MARGIN + ErrandTask.REACH;

        assertThat(BuilderLeash.strayed(squared(farthestWork), false)).isFalse();
    }

    @Test
    void a_builder_lost_in_the_world_with_nothing_to_do_is_brought_back() {
        assertThat(BuilderLeash.strayed(squared(BuilderLeash.LENGTH + 1), false)).isTrue();
        assertThat(BuilderLeash.strayed(squared(BuilderLeash.LENGTH), false)).isFalse();
    }

    @Test
    void a_builder_at_work_is_never_taken_from_it() {
        assertThat(BuilderLeash.strayed(squared(10 * BuilderLeash.LENGTH), true)).isFalse();
    }
}
