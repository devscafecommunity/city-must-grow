package com.devscafe.citymustgrow.core.quest;

import com.devscafe.citymustgrow.core.social.Conduct;
import java.util.Objects;

/** What settling a mission does: the server applies each to the world. */
public sealed interface Effect {

    /** How the one playing {@code role} stands with the player moves by {@code delta}. */
    record Relation(String role, int delta) implements Effect {
        public Relation {
            Objects.requireNonNull(role, "role");
        }
    }

    /** What the player showed of themselves (honesty, mercy...). */
    record Shown(Conduct.Event event) implements Effect {
        public Shown {
            Objects.requireNonNull(event, "event");
        }
    }

    /** Emeralds from the village's treasury to the player, as many as it holds up to {@code count}. */
    record Emeralds(int count) implements Effect {
        public Emeralds {
            if (count <= 0) {
                throw new IllegalArgumentException("no emeralds to give: " + count);
            }
        }
    }

    /** The problem is gone for good: no mission is born of the same origin again. */
    record Settled() implements Effect {
    }
}
