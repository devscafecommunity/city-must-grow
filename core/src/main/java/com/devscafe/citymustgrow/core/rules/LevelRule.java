package com.devscafe.citymustgrow.core.rules;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * What a village must show to reach a level: every requirement, a condition of the rule language
 * kept with the text it was written in, so the village can say which one it still lacks.
 */
public record LevelRule(int level, List<Requirement> requires) {

    /** The lowest level a rule can lead to: every village starts one below it. */
    public static final int FIRST = 2;

    /** One thing asked of the village, as the data pack wrote it. */
    public record Requirement(String text, Condition condition) {

        public static Requirement parse(String text) {
            return new Requirement(text, RuleParser.condition(text));
        }

        /**
         * What the requirement asks when it is plainly {@code metric >= n}: something a village can
         * count towards ("5 of 8 people"). Empty for anything written another way.
         */
        public Optional<Asked> asks() {
            if (condition instanceof Condition.Compare(var comparison, var left, var right)
                    && comparison == Condition.Comparison.GREATER_OR_EQUAL
                    && left instanceof Expression.Variable(var name)
                    && right instanceof Expression.Number(var count)) {
                return Optional.of(new Asked(name, count));
            }
            return Optional.empty();
        }
    }

    /** A metric and the least it must be worth. */
    public record Asked(String metric, double atLeast) {
    }

    public LevelRule {
        if (level < FIRST) {
            throw new IllegalArgumentException("a level rule leads to level " + FIRST + " or higher: " + level);
        }
        requires = List.copyOf(requires);
    }

    public static LevelRule of(int level, String... requires) {
        return new LevelRule(level, List.of(requires).stream().map(Requirement::parse).toList());
    }

    /** Whether everything asked holds; the requirements are looked at in order, up to the first that does not. */
    public boolean met(Metrics metrics) {
        return requires.stream().allMatch(requirement -> requirement.condition().test(metrics));
    }

    /** The requirements that do not hold yet, in the order they were written. */
    public List<Requirement> missing(Metrics metrics) {
        return requires.stream().filter(requirement -> !requirement.condition().test(metrics)).toList();
    }

    /**
     * The buildings the level plainly asks for, and how many of each: the requirements written as
     * {@code built.<id> >= n} (or {@code buildings.<id> >= n}). What a level asks in any other way
     * (people, food, a closed wall) is not something a village can simply build.
     */
    public Map<ResourceId, Integer> buildingsAsked() {
        var asked = new TreeMap<ResourceId, Integer>();
        for (var requirement : requires) {
            requirement.asks().ifPresent(plain -> building(plain.metric())
                    .ifPresent(id -> asked.merge(id, (int) Math.ceil(plain.atLeast()), Math::max)));
        }
        return asked;
    }

    private static Optional<ResourceId> building(String metric) {
        for (var family : List.of("built.", "buildings.")) {
            if (metric.startsWith(family)) {
                return Optional.of(ResourceId.parse(metric.substring(family.length())));
            }
        }
        return Optional.empty();
    }

    /** Every metric the requirements read, sorted. */
    public Set<String> variables() {
        var names = new TreeSet<String>();
        requires.forEach(requirement -> requirement.condition().collectVariables(names));
        return names;
    }
}
