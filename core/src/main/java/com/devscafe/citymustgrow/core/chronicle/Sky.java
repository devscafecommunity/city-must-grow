package com.devscafe.citymustgrow.core.chronicle;

import java.util.Locale;

/** The weather a village saw in a day, mildest first: a day is remembered by its worst. */
public enum Sky {
    CLEAR, RAIN, THUNDER;

    /** The worse of the two. */
    public Sky worst(Sky other) {
        return other.ordinal() > ordinal() ? other : this;
    }

    /** The word its beats are keyed by: {@code clear}, {@code rain}, {@code thunder}. */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
