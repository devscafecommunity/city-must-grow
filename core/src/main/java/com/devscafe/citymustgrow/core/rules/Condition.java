package com.devscafe.citymustgrow.core.rules;

import java.util.LinkedHashSet;
import java.util.Set;

/** Boolean expression of the rule language: comparisons combined with {@code and/or/not}. */
public sealed interface Condition {

    /** Holds whatever the metrics say: what a need or an answer with no condition of its own asks. */
    Condition ALWAYS = new Compare(Comparison.EQUAL, new Expression.Number(0), new Expression.Number(0));

    boolean test(Metrics metrics);

    void collectVariables(Set<String> into);

    default Set<String> variables() {
        var names = new LinkedHashSet<String>();
        collectVariables(names);
        return Set.copyOf(names);
    }

    record Compare(Comparison comparison, Expression left, Expression right) implements Condition {
        @Override
        public boolean test(Metrics metrics) {
            return comparison.test(left.evaluate(metrics), right.evaluate(metrics));
        }

        @Override
        public void collectVariables(Set<String> into) {
            left.collectVariables(into);
            right.collectVariables(into);
        }
    }

    record And(Condition left, Condition right) implements Condition {
        @Override
        public boolean test(Metrics metrics) {
            return left.test(metrics) && right.test(metrics);
        }

        @Override
        public void collectVariables(Set<String> into) {
            left.collectVariables(into);
            right.collectVariables(into);
        }
    }

    record Or(Condition left, Condition right) implements Condition {
        @Override
        public boolean test(Metrics metrics) {
            return left.test(metrics) || right.test(metrics);
        }

        @Override
        public void collectVariables(Set<String> into) {
            left.collectVariables(into);
            right.collectVariables(into);
        }
    }

    record Not(Condition operand) implements Condition {
        @Override
        public boolean test(Metrics metrics) {
            return !operand.test(metrics);
        }

        @Override
        public void collectVariables(Set<String> into) {
            operand.collectVariables(into);
        }
    }

    /** Comparison operators. Two-character symbols are listed first so they win when tokenising. */
    enum Comparison {
        LESS_OR_EQUAL("<=", (a, b) -> a <= b),
        GREATER_OR_EQUAL(">=", (a, b) -> a >= b),
        EQUAL("==", (a, b) -> a == b),
        NOT_EQUAL("!=", (a, b) -> a != b),
        LESS("<", (a, b) -> a < b),
        GREATER(">", (a, b) -> a > b);

        final String symbol;
        private final DoublePredicate2 predicate;

        Comparison(String symbol, DoublePredicate2 predicate) {
            this.symbol = symbol;
            this.predicate = predicate;
        }

        boolean test(double left, double right) {
            return predicate.test(left, right);
        }
    }

    /** Primitive two-argument predicate: boxed {@code Double == Double} would compare references. */
    @FunctionalInterface
    interface DoublePredicate2 {
        boolean test(double left, double right);
    }
}
