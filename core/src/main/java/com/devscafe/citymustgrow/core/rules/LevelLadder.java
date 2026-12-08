package com.devscafe.citymustgrow.core.rules;

import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * The levels a village climbs, one rule each, from {@link LevelRule#FIRST} up with none skipped.
 * Validation happens once, when the ladder is built: a rule reading an unknown metric is left out
 * with its number, and so is every level above a gap (it could never be reached).
 */
public final class LevelLadder {

    private final TreeMap<Integer, LevelRule> rules;

    private LevelLadder(TreeMap<Integer, LevelRule> rules) {
        this.rules = rules;
    }

    /** No rules: every village stays a hamlet. */
    public static LevelLadder none() {
        return new LevelLadder(new TreeMap<>());
    }

    /** Strict: any problem is a programming error. */
    public static LevelLadder of(List<LevelRule> rules, Predicate<String> knownMetric) {
        return ofValid(rules, knownMetric, problem -> {
            throw new IllegalArgumentException(problem);
        });
    }

    /** Lenient (data packs): what cannot be used is reported and left out, the rest still loads. */
    public static LevelLadder ofValid(List<LevelRule> rules, Predicate<String> knownMetric, Consumer<String> problems) {
        var valid = new TreeMap<Integer, LevelRule>();
        for (var rule : rules) {
            var unknown = rule.variables().stream().filter(knownMetric.negate()).toList();
            if (unknown.isEmpty()) {
                valid.put(rule.level(), rule);
            } else {
                problems.accept("level " + rule.level() + " reads unknown metrics: " + String.join(", ", unknown));
            }
        }
        var reachable = new TreeMap<Integer, LevelRule>();
        int expected = LevelRule.FIRST;
        for (var rule : valid.values()) {
            if (rule.level() != expected) {
                problems.accept("level " + rule.level() + " can never be reached: level " + expected + " is missing");
                break;
            }
            reachable.put(rule.level(), rule);
            expected++;
        }
        return new LevelLadder(reachable);
    }

    /** What it takes to rise from {@code level}; empty at the top. */
    public Optional<LevelRule> above(int level) {
        return Optional.ofNullable(rules.get(level + 1));
    }

    /** The highest level a village can reach: 1 with no rules. */
    public int top() {
        return rules.isEmpty() ? LevelRule.FIRST - 1 : rules.lastKey();
    }

    /** Lowest level first. */
    public List<LevelRule> rules() {
        return List.copyOf(rules.values());
    }
}
