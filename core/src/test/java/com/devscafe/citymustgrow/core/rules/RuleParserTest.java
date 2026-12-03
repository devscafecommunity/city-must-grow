package com.devscafe.citymustgrow.core.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class RuleParserTest {

    private static final Metrics METRICS = Metrics.of(Map.of(
            "population", 10.0,
            "food_days", 1.5,
            "stock.minecraft:oak_log", 700.0));

    @ParameterizedTest
    @CsvSource({
            "1 + 2 * 3, 7",
            "(1 + 2) * 3, 9",
            "10 - 4 - 3, 3",
            "12 / 4 / 3, 1",
            "-2 * 3, -6",
            "- (1 + 1), -2",
            "population * 64, 640",
            "stock.minecraft:oak_log / population, 70",
            "2.5 * 2, 5"})
    void evaluates_arithmetic_with_usual_precedence(String source, double expected) {
        assertThat(RuleParser.expression(source).evaluate(METRICS)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({
            "food_days < 2, true",
            "food_days >= 2, false",
            "population == 10, true",
            "population != 10, false",
            "food_days < 2 and population > 20, false",
            "food_days < 2 or population > 20, true",
            "not population > 20, true",
            "population > 5 and (food_days > 3 or stock.minecraft:oak_log > population * 64), true",
            "population <= 10 and population >= 10, true"})
    void evaluates_conditions(String source, boolean expected) {
        assertThat(RuleParser.condition(source).test(METRICS)).isEqualTo(expected);
    }

    @Test
    void and_binds_tighter_than_or() {
        // true or (false and false) = true ; (true or false) and false would be false
        assertThat(RuleParser.condition("population == 10 or population == 1 and population == 2").test(METRICS))
                .isTrue();
    }

    @Test
    void lists_the_variables_it_reads() {
        assertThat(RuleParser.condition("food_days < 2 and stock.minecraft:oak_log > population * 3").variables())
                .isEqualTo(Set.of("food_days", "stock.minecraft:oak_log", "population"));
    }

    @Test
    void division_by_zero_yields_zero_instead_of_infinity() {
        assertThat(RuleParser.expression("population / 0").evaluate(METRICS)).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "1 +", "(1 + 2", "1 2", "population <", "a < b <", "and", "1 < 2 )", "3 $ 4"})
    void rejects_malformed_input_with_a_position(String source) {
        assertThatThrownBy(() -> RuleParser.condition(source))
                .isInstanceOf(RuleSyntaxException.class)
                .hasMessageContaining("at column");
    }

    @Test
    void a_bare_expression_is_not_a_condition() {
        assertThatThrownBy(() -> RuleParser.condition("population + 1"))
                .isInstanceOf(RuleSyntaxException.class);
    }
}
