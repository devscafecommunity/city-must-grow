package com.devscafe.citymustgrow.core.rules;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.DoubleBinaryOperator;

/** Numeric expression of the rule language: numbers, metrics and {@code + - * /}. */
public sealed interface Expression {

    double evaluate(Metrics metrics);

    void collectVariables(Set<String> into);

    default Set<String> variables() {
        var names = new LinkedHashSet<String>();
        collectVariables(names);
        return Set.copyOf(names);
    }

    record Number(double value) implements Expression {
        @Override
        public double evaluate(Metrics metrics) {
            return value;
        }

        @Override
        public void collectVariables(Set<String> into) {
        }
    }

    record Variable(String name) implements Expression {
        @Override
        public double evaluate(Metrics metrics) {
            return metrics.value(name);
        }

        @Override
        public void collectVariables(Set<String> into) {
            into.add(name);
        }
    }

    record Negate(Expression operand) implements Expression {
        @Override
        public double evaluate(Metrics metrics) {
            return -operand.evaluate(metrics);
        }

        @Override
        public void collectVariables(Set<String> into) {
            operand.collectVariables(into);
        }
    }

    record Binary(Operator operator, Expression left, Expression right) implements Expression {
        @Override
        public double evaluate(Metrics metrics) {
            return operator.apply(left.evaluate(metrics), right.evaluate(metrics));
        }

        @Override
        public void collectVariables(Set<String> into) {
            left.collectVariables(into);
            right.collectVariables(into);
        }
    }

    /** Arithmetic operators with their binding power (higher binds tighter). */
    enum Operator {
        ADD("+", 1, Double::sum),
        SUBTRACT("-", 1, (a, b) -> a - b),
        MULTIPLY("*", 2, (a, b) -> a * b),
        /** Division by zero yields 0 so a rule can never poison the simulation with NaN/Infinity. */
        DIVIDE("/", 2, (a, b) -> b == 0 ? 0 : a / b);

        final String symbol;
        final int precedence;
        private final DoubleBinaryOperator function;

        Operator(String symbol, int precedence, DoubleBinaryOperator function) {
            this.symbol = symbol;
            this.precedence = precedence;
            this.function = function;
        }

        double apply(double left, double right) {
            return function.applyAsDouble(left, right);
        }
    }
}
