package com.devscafe.citymustgrow.core.quest;

import com.devscafe.citymustgrow.core.social.Line;
import java.util.List;
import java.util.Objects;

/**
 * How a mission goes, as its source makes it of an offer: the title and the giver's words, the
 * people to talk to (each a {@link Step}, in any order) and how it may end (each a {@link Choice},
 * open once every required step is done, settled with the giver), and what the player is handed
 * when they take it ({@code given}: a letter to carry).
 */
public record QuestPlan(Line title, Line pitch, List<Step> steps, List<Choice> choices, int days, List<Effect> given) {

    public QuestPlan {
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(pitch, "pitch");
        steps = List.copyOf(steps);
        choices = List.copyOf(choices);
        given = List.copyOf(given);
        if (choices.isEmpty() || days <= 0) {
            throw new IllegalArgumentException("a mission ends some way, within some days");
        }
    }

    /** A mission that gives the player nothing when it is taken. */
    public QuestPlan(Line title, Line pitch, List<Step> steps, List<Choice> choices, int days) {
        this(title, pitch, steps, choices, days, List.of());
    }

    /**
     * Something to do: what the player is told to do, what is said when it is done, and what it asks
     * ({@link Objective}). {@code role} is the person it waits on, or the place it sends the player to
     * (the objective's {@link Objective#goesTo()}). A counted objective's hint ends with a number: how
     * many are done ({@link #hintAt}).
     */
    public record Step(String role, Line hint, Line said, boolean required, Objective objective) {
        public Step {
            Objects.requireNonNull(role, "role");
            Objects.requireNonNull(hint, "hint");
            Objects.requireNonNull(said, "said");
            Objects.requireNonNull(objective, "objective");
        }

        /** Someone to talk to. */
        public Step(String role, Line hint, Line said, boolean required) {
            this(role, hint, said, required, new Objective.Talk());
        }

        /** The hint with {@code tally} for its last number, when the objective is counted. */
        public Line hintAt(int tally) {
            var args = new java.util.ArrayList<>(hint.args());
            if (objective.needed() <= 1 || args.isEmpty() || args.getLast().kind() != Line.Kind.NUMBER) {
                return hint;
            }
            args.set(args.size() - 1, Line.Part.number(Math.min(tally, objective.needed())));
            return new Line(hint.key(), hint.fallback(), args);
        }
    }

    /** One way it may end, what the giver says to it, and what it does. */
    public record Choice(String key, Line label, Line reply, List<Effect> effects) {
        public Choice {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(label, "label");
            Objects.requireNonNull(reply, "reply");
            effects = List.copyOf(effects);
        }
    }
}
