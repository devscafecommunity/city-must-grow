package com.devscafe.citymustgrow.core.village;

import java.util.Objects;
import java.util.UUID;

/** Stable identity of a village, persisted with its data. */
public record VillageId(UUID value) {

    public VillageId {
        Objects.requireNonNull(value, "value");
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
