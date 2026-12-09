package com.devscafe.citymustgrow.core.rules;

import java.util.List;
import java.util.Set;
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

    /** Every metric the requirements read, sorted. */
    public Set<String> variables() {
        var names = new TreeSet<String>();
        requires.forEach(requirement -> requirement.condition().collectVariables(names));
        return names;
    }
}
