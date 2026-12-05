package com.devscafe.citymustgrow.core.colony;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ColonySettingsTest {

    private final ColonySettings settings = ColonySettings.DEFAULT;

    @Test
    void generations_a_and_b_have_the_base_requirements() {
        assertThat(settings.requirements(0)).isEqualTo(settings.base());
        assertThat(settings.requirements(1)).isEqualTo(settings.base());
    }

    @Test
    void from_the_ramp_start_each_generation_asks_for_more() {
        var c = settings.requirements(2);
        var d = settings.requirements(3);

        assertThat(c.population()).isEqualTo(settings.base().population() + settings.step().population());
        assertThat(d.population()).isGreaterThan(c.population());
        assertThat(d.minScore()).isGreaterThan(c.minScore());
        assertThat(d.foodDays()).isGreaterThan(c.foodDays());
        assertThat(d.cooldownDays()).isGreaterThan(c.cooldownDays());
        assertThat(c.cartographerLevel()).isEqualTo(3);
    }

    @Test
    void the_ramp_start_is_configurable() {
        var late = new ColonySettings(true, 512, 4, 8, 1024, 4, 2, 4, 6, settings.base(), settings.step(),
                settings.site(), 32, 128, 480, 64);

        assertThat(late.requirements(3)).isEqualTo(late.base());
        assertThat(late.requirements(4)).isNotEqualTo(late.base());
    }

    @Test
    void the_requirements_never_pass_what_the_game_allows() {
        var far = settings.requirements(500);

        assertThat(far.minScore()).isLessThanOrEqualTo(100);
        assertThat(far.cartographerLevel()).isLessThanOrEqualTo(Requirements.MAX_CARTOGRAPHER_LEVEL);
    }
}
