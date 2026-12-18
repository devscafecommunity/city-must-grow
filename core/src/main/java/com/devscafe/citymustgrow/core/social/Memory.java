package com.devscafe.citymustgrow.core.social;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * The last thing a player did that one of a village's people keeps in mind, and whether they spoke
 * of it yet: the next talk within {@link #RECALL_DAYS} brings it up, once.
 *
 * @param kind what it was
 * @param day  when
 * @param item the gift, for a gift
 * @param told whether they brought it up already
 */
public record Memory(Kind kind, long day, Optional<ResourceId> item, boolean told) {

    /** What is remembered. */
    public enum Kind {
        /** A gift they loved. */
        LOVED_GIFT,
        /** A gift they disliked. */
        DISLIKED_GIFT,
        /** A favour of theirs the player did. */
        FAVOUR_DONE,
        /** The player struck them. */
        HURT,
        /** The player struck one of their family. */
        KIN_HURT,
        /** The player killed one of their family. */
        KIN_KILLED,
        /** The player comforted them in a bad hour. */
        COMFORTED;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** A memory is brought up within this many days of it; past that it is only kept. */
    public static final long RECALL_DAYS = 10;

    public Memory {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(item, "item");
    }

    public static Memory of(Kind kind, long day) {
        return new Memory(kind, day, Optional.empty(), false);
    }

    /** Whether it is still to be brought up on {@code day}: from the next day on, within {@link #RECALL_DAYS}. */
    public boolean fresh(long day) {
        return !told && day > this.day && day - this.day <= RECALL_DAYS;
    }

    public Memory spoken() {
        return new Memory(kind, day, item, true);
    }
}
