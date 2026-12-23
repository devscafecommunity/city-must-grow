package com.devscafe.citymustgrow.core.apprentice;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

/**
 * A chapter of a craft's path, written by hand: what it asks, what the master notices on the way,
 * what it gives, and the rank it ends in.
 *
 * @param goals     what it asks, in the order they are shown
 * @param otherwise what it asks instead where the world lacks what {@code needs} names; empty: the same
 * @param needs     what the world must have for {@code goals} ({@link #OTHER_MASTER}); empty: nothing
 * @param remarks   things the master has a line for when they happen during the chapter, each once;
 *                  never needed to end it
 * @param choice    how it may be settled, when there is more than one way
 * @param reward    what ending it gives
 * @param grants    the rank ending it gives; {@link Rank#NONE}: the rank stays
 * @param days      days it must be done in, counted from its start; 0: no hurry
 * @param guide     the chapter of the craft's book that teaches it; empty: none
 */
public record Chapter(String id, List<Goal> goals, List<Goal> otherwise, String needs, List<Goal> remarks,
                      Optional<Choice> choice, Reward reward, Rank grants, int days, String guide) {

    /** A master of the same craft in another village. */
    public static final String OTHER_MASTER = "other_master";

    /** What ending a chapter gives: emeralds, items ({@code id} to count) and standing with the master's village. */
    public record Reward(int emeralds, Map<String, Integer> items, int standing) {

        public static final Reward NONE = new Reward(0, Map.of(), 0);

        public Reward {
            items = Collections.unmodifiableMap(new TreeMap<>(items));
        }
    }

    /** The ways a chapter may be settled. */
    public record Choice(List<Option> options) {

        public Choice {
            options = List.copyOf(options);
            if (options.size() < 2) {
                throw new IllegalArgumentException("a choice needs two ways");
            }
        }

        public Optional<Option> option(String id) {
            return options.stream().filter(option -> option.id().equals(id)).findFirst();
        }
    }

    /**
     * One way to settle a chapter, and what it does beyond the chapter's reward.
     *
     * @param conduct what it does to the player's conduct, by trait
     */
    public record Option(String id, Map<String, Integer> conduct, int emeralds, int standing) {

        public Option {
            Objects.requireNonNull(id, "id");
            conduct = Collections.unmodifiableMap(new TreeMap<>(conduct));
        }
    }

    public Chapter {
        Objects.requireNonNull(id, "id");
        goals = List.copyOf(goals);
        otherwise = List.copyOf(otherwise);
        remarks = List.copyOf(remarks);
        Objects.requireNonNull(needs, "needs");
        Objects.requireNonNull(reward, "reward");
        Objects.requireNonNull(grants, "grants");
        Objects.requireNonNull(guide, "guide");
        if (goals.isEmpty()) {
            throw new IllegalArgumentException("a chapter asks something: " + id);
        }
        if (!needs.isEmpty() && otherwise.isEmpty()) {
            throw new IllegalArgumentException("a chapter that needs " + needs + " says what to do without it: " + id);
        }
    }

    /** What it asks: {@code otherwise} when the world lacked what it needs. */
    public List<Goal> asked(boolean without) {
        return without && !otherwise.isEmpty() ? otherwise : goals;
    }
}
