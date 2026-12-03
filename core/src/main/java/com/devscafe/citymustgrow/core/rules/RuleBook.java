package com.devscafe.citymustgrow.core.rules;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * A validated, ordered set of rules. Validation happens once, when the book is built: a rule
 * reading an unknown metric is rejected with its id instead of failing every day at runtime.
 */
public final class RuleBook {

    private final List<Rule> rules;

    private RuleBook(List<Rule> rules) {
        this.rules = rules.stream()
                .sorted(Comparator.comparingInt(Rule::priority).thenComparing(Rule::id))
                .toList();
    }

    /** Strict: any invalid rule is a programming error. */
    public static RuleBook of(List<Rule> rules, Predicate<String> knownMetric) {
        rules.forEach(rule -> problem(rule, knownMetric).ifPresent(message -> {
            throw new IllegalArgumentException(message);
        }));
        return new RuleBook(rules);
    }

    /** Lenient (data packs): invalid rules are reported and left out, the rest still load. */
    public static RuleBook ofValid(List<Rule> rules, Predicate<String> knownMetric, Consumer<String> problems) {
        var valid = new ArrayList<Rule>();
        rules.forEach(rule -> problem(rule, knownMetric).ifPresentOrElse(problems, () -> valid.add(rule)));
        return new RuleBook(valid);
    }

    public static RuleBook empty() {
        return new RuleBook(List.of());
    }

    public static Optional<String> problem(Rule rule, Predicate<String> knownMetric) {
        var unknown = rule.when().variables().stream().filter(knownMetric.negate()).sorted().toList();
        return unknown.isEmpty()
                ? Optional.empty()
                : Optional.of("rule " + rule.id() + " reads unknown metrics: " + String.join(", ", unknown));
    }

    /** Rules in application order: ascending priority, then id. */
    public List<Rule> rules() {
        return rules;
    }
}
