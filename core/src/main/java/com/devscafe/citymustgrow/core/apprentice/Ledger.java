package com.devscafe.citymustgrow.core.apprentice;

import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

/**
 * One player's standing in the crafts: the apprenticeship in progress (never more than one), the
 * rank reached in each craft (a finished one is kept for good), and the day from which a master
 * takes the player on again after one was left.
 */
public record Ledger(Optional<Apprenticeship> current, Map<String, Rank> ranks, long freeFrom) {

    public static final Ledger EMPTY = new Ledger(Optional.empty(), Map.of(), 0);

    public Ledger {
        Objects.requireNonNull(current, "current");
        ranks = Collections.unmodifiableMap(new TreeMap<>(ranks));
    }

    /** The rank reached in {@code craft}. */
    public Rank rank(String craft) {
        return ranks.getOrDefault(craft, Rank.NONE);
    }

    /** Whether the profession of {@code craft} was obtained. */
    public boolean mastered(String craft) {
        return rank(craft) == Rank.MASTER;
    }

    /** Whether the player is or ever was of {@code craft}. */
    public boolean everOf(String craft) {
        return rank(craft) != Rank.NONE;
    }

    public boolean bound() {
        return current.isPresent();
    }

    Ledger with(Apprenticeship next) {
        return new Ledger(Optional.of(next), ranks, freeFrom);
    }

    Ledger ranked(String craft, Rank rank) {
        var more = new TreeMap<>(ranks);
        if (rank.ordinal() > rank(craft).ordinal()) {
            more.put(craft, rank);
        }
        return new Ledger(current, more, freeFrom);
    }
}
