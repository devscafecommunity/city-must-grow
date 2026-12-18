package com.devscafe.citymustgrow.core.social;

import java.util.Objects;
import java.util.Optional;

/**
 * What else one person keeps of one player besides the relation: the day of the last gesture
 * ({@link Gesture}), of the last keepsake they gave, of the last word they heard of the player from
 * someone else, and the last thing the player did that they remember ({@link Memory}).
 */
public record Ties(long gestureDay, long keepsakeDay, long hearsayDay, Optional<Memory> memory) {

    public static final Ties NONE = new Ties(-1, -1, -1, Optional.empty());

    public Ties {
        Objects.requireNonNull(memory, "memory");
    }

    public Ties gestured(long day) {
        return new Ties(day, keepsakeDay, hearsayDay, memory);
    }

    public Ties gave(long day) {
        return new Ties(gestureDay, day, hearsayDay, memory);
    }

    public Ties heard(long day) {
        return new Ties(gestureDay, keepsakeDay, day, memory);
    }

    public Ties remembering(Memory remembered) {
        return new Ties(gestureDay, keepsakeDay, hearsayDay, Optional.of(remembered));
    }

    /** The memory, now spoken of. */
    public Ties recalled() {
        return new Ties(gestureDay, keepsakeDay, hearsayDay, memory.map(Memory::spoken));
    }
}
