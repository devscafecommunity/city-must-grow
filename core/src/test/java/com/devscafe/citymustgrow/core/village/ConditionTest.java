package com.devscafe.citymustgrow.core.village;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class ConditionTest {

    private static final int TOWN = VillageLevel.TOWN;

    static Stream<Arguments> cases() {
        return Stream.of(
                Arguments.of(new Condition.Signs(false, 0, 0, TOWN, TOWN, 40), Condition.STABLE),
                Arguments.of(new Condition.Signs(false, 0, 0, TOWN, TOWN, Condition.FLOURISHING_FROM), Condition.FLOURISHING),
                Arguments.of(new Condition.Signs(false, 0, 0, TOWN, VillageLevel.CITY, 90), Condition.DIMINISHED),
                Arguments.of(new Condition.Signs(false, 1, 0, TOWN, TOWN, 90), Condition.DECLINING),
                Arguments.of(new Condition.Signs(false, 0, 1, TOWN, VillageLevel.CITY, 10), Condition.DECLINING),
                // Rationing outweighs everything else the village shows.
                Arguments.of(new Condition.Signs(true, 5, 5, TOWN, VillageLevel.CITY, 90), Condition.IN_CRISIS));
    }

    @ParameterizedTest
    @MethodSource("cases")
    void the_first_condition_whose_signs_hold_is_the_villages(Condition.Signs signs, Condition expected) {
        assertThat(Condition.of(signs)).isEqualTo(expected);
    }

    @Test
    void each_condition_has_a_key_a_front_end_translates() {
        assertThat(Stream.of(Condition.values()).map(Condition::key))
                .containsExactly("in_crisis", "declining", "diminished", "flourishing", "stable");
    }
}
