package com.devscafe.citymustgrow.core.rules;

import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * A validated, ordered set of rules. Validation happens once, when the book is built: a rule
 * reading an unknown metric is rejected with its id instead of failing every day at runtime.
 */
public final class RuleBook {

    private final List<Rule> rules;

    private RuleBook(List<Rule> rules) {
        this.rules = rules;
    }

    public static RuleBook of(List<Rule> rules, Predicate<String> knownMetric) {
        rules.forEach(rule -> validate(rule, knownMetric));
        return new RuleBook(rules.stream()
                .sorted(Comparator.comparingInt(Rule::priority).thenComparing(Rule::id))
                .toList());
    }

    public static RuleBook empty() {
        return new RuleBook(List.of());
    }

    /** Rules in application order: ascending priority, then id. */
    public List<Rule> rules() {
        return rules;
    }

    private static void validate(Rule rule, Predicate<String> knownMetric) {
        var unknown = rule.when().variables().stream().filter(knownMetric.negate()).sorted().toList();
        if (!unknown.isEmpty()) {
            throw new IllegalArgumentException("rule " + rule.id() + " reads unknown metrics: "
                    + unknown.stream().collect(Collectors.joining(", ")));
        }
    }
}
