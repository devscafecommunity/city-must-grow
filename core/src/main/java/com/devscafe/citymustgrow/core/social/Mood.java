package com.devscafe.citymustgrow.core.social;

import java.util.Locale;

/**
 * What weighs on a village these days, as its people speak of it: what colours their greetings,
 * their answers about the village and what they say among themselves.
 */
public enum Mood {
    /** Nothing in particular. */
    CALM,
    /** It does well (prosperity from {@link #THRIVING_AT}). */
    THRIVING,
    /** Hostiles were seen about it lately. */
    AFRAID,
    /** It rations its food. */
    HUNGRY,
    /** Some of its people were killed lately. */
    MOURNING;

    /** Prosperity from which a calm village thrives. */
    public static final int THRIVING_AT = 70;

    /** The mood of a village: grief first, then hunger, then fear, then how well it does. */
    public static Mood of(boolean rationing, long threats, long deaths, int prosperity) {
        if (deaths > 0) {
            return MOURNING;
        }
        if (rationing) {
            return HUNGRY;
        }
        if (threats > 0) {
            return AFRAID;
        }
        return prosperity >= THRIVING_AT ? THRIVING : CALM;
    }

    /** Whether something weighs on the village (a calm or thriving one has nothing to complain of). */
    public boolean troubled() {
        return this == AFRAID || this == HUNGRY || this == MOURNING;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
