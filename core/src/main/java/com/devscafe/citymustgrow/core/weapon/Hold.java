package com.devscafe.citymustgrow.core.weapon;

/** How a family is held. */
public enum Hold {
    ONE_HAND, TWO_HAND, HYBRID, POLE;

    public String key() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    /** Whether it takes both hands always. */
    public boolean bothHands() {
        return this == TWO_HAND || this == POLE;
    }
}
