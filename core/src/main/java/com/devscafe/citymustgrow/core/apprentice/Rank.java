package com.devscafe.citymustgrow.core.apprentice;

import java.util.Locale;

/** Where one stands in a craft, after the medieval guilds. */
public enum Rank {
    /** Never taken on. */
    NONE,
    APPRENTICE,
    /** Trusted with work of one's own, and sent to travel. */
    JOURNEYMAN,
    /** The masterpiece was judged good: the profession is one's own, for good. */
    MASTER;

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public boolean atLeast(Rank other) {
        return ordinal() >= other.ordinal();
    }

    /** The rank of a key; {@link #NONE} for one nobody knows (old or foreign data). */
    public static Rank of(String key) {
        for (var rank : values()) {
            if (rank.key().equals(key)) {
                return rank;
            }
        }
        return NONE;
    }
}
