package com.devscafe.citymustgrow.core.quest;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.Objects;
import java.util.Set;

/**
 * Something a player did in the world that may move one of their missions on (decision missoes §11):
 * the server tells each to the log ({@link QuestLog#advance}), and each step's {@link Objective} says
 * how far it gets it.
 */
public sealed interface Deed {

    /** Where the player stands now, and the missions whose letter they carry (by id). */
    record Arrived(Position at, Set<Long> letters) implements Deed {
        public Arrived {
            Objects.requireNonNull(at, "at");
            letters = Set.copyOf(letters);
        }
    }

    /**
     * The player killed something at {@code at}; {@code kinds} is everything it counts as (its type's
     * id, {@link Objective.Slay#MONSTER} for any monster, {@link Objective.Slay#BANDIT} for an outlaw).
     */
    record Slain(Set<String> kinds, Position at) implements Deed {
        public Slain {
            kinds = Set.copyOf(kinds);
            Objects.requireNonNull(at, "at");
        }
    }

    /** The bandits' hideout on the site at {@code site} is cleared. */
    record Cleared(Position site) implements Deed {
        public Cleared {
            Objects.requireNonNull(site, "site");
        }
    }
}
