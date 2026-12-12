package com.devscafe.citymustgrow.core.village;

import java.util.Objects;
import java.util.UUID;

/** Identity of one {@link Inhabitant}; it survives the body changing (villager to actor and back). */
public record InhabitantId(UUID value) implements Comparable<InhabitantId> {

    public InhabitantId {
        Objects.requireNonNull(value, "value");
    }

    @Override
    public int compareTo(InhabitantId other) {
        return value.compareTo(other.value);
    }
}
