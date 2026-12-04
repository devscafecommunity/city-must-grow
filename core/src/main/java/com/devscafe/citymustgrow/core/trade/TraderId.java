package com.devscafe.citymustgrow.core.trade;

import java.util.Objects;
import java.util.UUID;

/** Who trades with a village: a player's UUID, so standing survives renames. */
public record TraderId(UUID value) {

    public TraderId {
        Objects.requireNonNull(value, "value");
    }
}
