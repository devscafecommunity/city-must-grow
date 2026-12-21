package com.devscafe.citymustgrow.core.weapon;

/** Where a part goes on a weapon, from the business end to the butt. */
public enum Slot {
    HEAD, GUARD, GRIP, POMMEL;

    /** The name data packs and model data use. */
    public String key() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
