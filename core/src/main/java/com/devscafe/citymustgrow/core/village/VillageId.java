package com.devscafe.citymustgrow.core.village;

import java.util.Objects;
import java.util.UUID;

/** Stable identity of a village, persisted with its data. Natural order is the UUID order. */
public record VillageId(UUID value) implements Comparable<VillageId> {

    public VillageId {
        Objects.requireNonNull(value, "value");
    }

    public static VillageId parse(String raw) {
        return new VillageId(UUID.fromString(raw));
    }

    @Override
    public int compareTo(VillageId other) {
        return value.compareTo(other.value);
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
