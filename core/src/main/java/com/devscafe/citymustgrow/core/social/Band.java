package com.devscafe.citymustgrow.core.social;

/** How a person stands with a player, from the value of their {@link Relation}. */
public enum Band {
    /** Below −50: will not talk. */
    HOSTILE,
    /** −50 to −11: curt about anything personal. */
    WARY,
    /** −10 to 10: a stranger, or someone known but no more. */
    NEUTRAL,
    /** 11 to 40: tells rumours. */
    FRIENDLY,
    /** 41 to 75: greets the player by name. */
    FRIEND,
    /** Above 75. */
    CONFIDANT;

    public static Band of(int value) {
        if (value < -50) {
            return HOSTILE;
        }
        if (value <= -11) {
            return WARY;
        }
        if (value <= 10) {
            return NEUTRAL;
        }
        if (value <= 40) {
            return FRIENDLY;
        }
        return value <= 75 ? FRIEND : CONFIDANT;
    }

    /** At least as close as {@code other}. */
    public boolean atLeast(Band other) {
        return compareTo(other) >= 0;
    }

    /** The name a front end words it by ({@code friendly}). */
    public String key() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
