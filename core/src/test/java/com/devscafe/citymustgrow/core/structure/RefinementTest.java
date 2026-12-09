package com.devscafe.citymustgrow.core.structure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import org.junit.jupiter.api.Test;

class RefinementTest {

    private static final Refinement WINDOWS = new Refinement("windows", Measures.WINDOW_SHARE, 0.1, 0.3, "light gets in");

    @Test
    void a_measure_within_its_bounds_breaks_nothing() {
        assertThat(WINDOWS.broken(Map.of(Measures.WINDOW_SHARE, 0.1))).isEmpty();
        assertThat(WINDOWS.broken(Map.of(Measures.WINDOW_SHARE, 0.3))).isEmpty();
    }

    @Test
    void a_measure_past_a_bound_says_what_it_is_and_what_it_should_be() {
        assertThat(WINDOWS.broken(Map.of(Measures.WINDOW_SHARE, 0.05))).contains("windows: window_share is 0.05, not 0.10 to 0.30");
        assertThat(WINDOWS.broken(Map.of(Measures.WINDOW_SHARE, 0.5))).isPresent();
        assertThat(WINDOWS.broken(Map.of())).contains("windows: no measure window_share");
        assertThat(new Refinement("a_light", Measures.LIGHTS, 1, Double.MAX_VALUE, "").broken(Map.of(Measures.LIGHTS, 0.0)))
                .contains("a_light: lights is 0, not 1 to any");
    }

    @Test
    void bounds_the_wrong_way_round_are_no_rule() {
        assertThatThrownBy(() -> new Refinement("windows", Measures.WINDOW_SHARE, 0.3, 0.1, ""))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void each_kind_of_structure_has_its_own_rules() {
        assertThat(Refinements.of(HouseGenerator.TYPE)).isSameAs(Refinements.HOUSE).isNotEmpty();
        assertThat(Refinements.of("tower")).isEmpty();
    }
}
