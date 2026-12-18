package com.devscafe.citymustgrow.core.social;

import java.util.Objects;
import java.util.Optional;

/**
 * What else one person keeps of one player besides the relation: the day of the last gesture
 * ({@link Gesture}), of the last keepsake they gave, of the last word they heard of the player from
 * someone else, of the last time the player pressed them ({@link Speech}), what they last refused to
 * talk about, until when they will not hear of courting, and the last thing the player did that they
 * remember ({@link Memory}).
 */
public record Ties(long gestureDay, long keepsakeDay, long hearsayDay, Optional<Memory> memory, long speechDay,
                   Optional<Refusal> refused, long courtClosedUntil) {

    /** A topic they would not talk about, on a day: what the player may press them on. */
    public record Refusal(Conversation.Topic topic, long day) {

        public Refusal {
            Objects.requireNonNull(topic, "topic");
        }
    }

    public static final Ties NONE = new Ties(-1, -1, -1, Optional.empty(), -1, Optional.empty(), -1);

    public Ties {
        Objects.requireNonNull(memory, "memory");
        Objects.requireNonNull(refused, "refused");
    }

    public Ties(long gestureDay, long keepsakeDay, long hearsayDay, Optional<Memory> memory) {
        this(gestureDay, keepsakeDay, hearsayDay, memory, -1, Optional.empty(), -1);
    }

    public Ties gestured(long day) {
        return new Ties(day, keepsakeDay, hearsayDay, memory, speechDay, refused, courtClosedUntil);
    }

    public Ties gave(long day) {
        return new Ties(gestureDay, day, hearsayDay, memory, speechDay, refused, courtClosedUntil);
    }

    public Ties heard(long day) {
        return new Ties(gestureDay, keepsakeDay, day, memory, speechDay, refused, courtClosedUntil);
    }

    public Ties remembering(Memory remembered) {
        return new Ties(gestureDay, keepsakeDay, hearsayDay, Optional.of(remembered), speechDay, refused, courtClosedUntil);
    }

    /** The memory, now spoken of. */
    public Ties recalled() {
        return new Ties(gestureDay, keepsakeDay, hearsayDay, memory.map(Memory::spoken), speechDay, refused, courtClosedUntil);
    }

    /** They pressed on {@code day} (the refusal is spent either way). */
    public Ties pressed(long day) {
        return new Ties(gestureDay, keepsakeDay, hearsayDay, memory, day, Optional.empty(), courtClosedUntil);
    }

    /** They would not talk of {@code topic} on {@code day}. */
    public Ties refusing(Conversation.Topic topic, long day) {
        return new Ties(gestureDay, keepsakeDay, hearsayDay, memory, speechDay, Optional.of(new Refusal(topic, day)), courtClosedUntil);
    }

    /** They will not hear of courting before {@code day}. */
    public Ties closedUntil(long day) {
        return new Ties(gestureDay, keepsakeDay, hearsayDay, memory, speechDay, refused, day);
    }
}
