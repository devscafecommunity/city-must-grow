package com.devscafe.citymustgrow.core.rules;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * Something a village may be short of (food, shelter, room for its goods) and what it does about
 * it. A need exists while its condition holds ({@code when}); then it presses with its
 * {@code pressure} plus its {@code urgency}, an expression over the village's metrics (never below
 * zero), {@link #MOST_PRESSURE} at most: food presses harder as the days of food run out.
 *
 * <p>Its {@code answers} are a ladder, in order: the village takes the first building its level has
 * opened to it and whose own condition holds (the question that tells one answer from the next:
 * "is there a watchtower yet?"). An answer may also be a work that is no building
 * ({@link VillageWork}: lamps, the wall, more guards): the village does every one of those that is
 * open while the need presses, alongside the building. A need that looks to the {@code nextLevel}
 * also answers, before its ladder, with every building the village's next level asks for and it
 * has too few of: that is how a village with nothing pressing walks on to its next level by itself.
 */
public record Need(ResourceId id, double pressure, Expression urgency, Condition when, boolean nextLevel,
                   List<Answer> answers) {

    public static final double MOST_PRESSURE = 100;

    private static final Expression NONE = new Expression.Number(0);

    /**
     * What answers the need, while {@code when} holds: the building {@code id}, or, if it is a
     * {@code work}, the {@link VillageWork} of that id.
     */
    public record Answer(ResourceId id, Condition when, boolean work) {

        public Answer {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(when, "when");
        }

        /** A building, while {@code when} holds. */
        public Answer(ResourceId building, Condition when) {
            this(building, when, false);
        }

        /** A building, whenever the need exists. */
        public Answer(ResourceId building) {
            this(building, Condition.ALWAYS);
        }

        /** A work that is no building, while {@code when} holds. */
        public static Answer work(VillageWork work, String when) {
            return new Answer(work.id(), RuleParser.condition(when), true);
        }
    }

    public Need {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(urgency, "urgency");
        Objects.requireNonNull(when, "when");
        answers = List.copyOf(answers);
        if (pressure < 0 || pressure > MOST_PRESSURE) {
            throw new IllegalArgumentException("pressure must be 0.." + (int) MOST_PRESSURE + ": " + pressure);
        }
    }

    /** A fixed pressure, one building for an answer. */
    public static Need of(String id, double pressure, String when, String building) {
        return new Need(ResourceId.parse(id), pressure, NONE, RuleParser.condition(when), false,
                List.of(new Answer(ResourceId.parse(building))));
    }

    /** The same need, pressing harder by {@code expression} (when it is above zero). */
    public Need rising(String expression) {
        return new Need(id, pressure, RuleParser.expression(expression), when, nextLevel, answers);
    }

    /** The same need, answered by this ladder. */
    public Need answeredBy(List<Answer> ladder) {
        return new Need(id, pressure, urgency, when, nextLevel, ladder);
    }

    /** The same need, also answered by what the village's next level asks for. */
    public Need lookingToTheNextLevel() {
        return new Need(id, pressure, urgency, when, true, answers);
    }

    /** How hard the need presses on a village with these metrics: 0 while its condition does not hold. */
    public double pressureFor(Metrics metrics) {
        if (!when.test(metrics)) {
            return 0;
        }
        return Math.min(MOST_PRESSURE, pressure + Math.max(0, urgency.evaluate(metrics)));
    }

    /** Every metric the need and its answers read, sorted. */
    public Set<String> variables() {
        var names = new TreeSet<String>();
        when.collectVariables(names);
        urgency.collectVariables(names);
        answers.forEach(answer -> answer.when().collectVariables(names));
        return names;
    }
}
