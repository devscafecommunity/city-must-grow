package com.devscafe.citymustgrow.core.formation;

import java.util.Objects;

/** One under a player's command: an id unique among them, and his class of troops. */
public record Soldier(String id, TroopClass troopClass) {

    public Soldier {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(troopClass, "troopClass");
    }
}
