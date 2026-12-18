package com.devscafe.citymustgrow.core.social;

import com.devscafe.citymustgrow.core.village.InhabitantId;
import java.util.Locale;

/**
 * How two people of a village get on, kin aside: friends, rivals, or nothing much. It is theirs
 * from the start (drawn from who the two are, the same whichever of them is asked) and shows in what
 * they say of each other and to each other.
 */
public enum Bond {
    NONE,
    FRIENDS,
    RIVALS;

    /** Of every hundred pairs, this many are friends... */
    static final int FRIENDS_IN_100 = 18;
    /** ...and this many rivals. */
    static final int RIVALS_IN_100 = 10;

    /** The bond between {@code a} and {@code b}: the same either way round; none with oneself. */
    public static Bond between(InhabitantId a, InhabitantId b) {
        int order = a.value().compareTo(b.value());
        if (order == 0) {
            return NONE;
        }
        var first = order < 0 ? a : b;
        var second = order < 0 ? b : a;
        long mixed = first.value().getMostSignificantBits() * 0xD6E8FEB86659FD93L
                ^ first.value().getLeastSignificantBits() * 0x9E3779B97F4A7C15L
                ^ second.value().getMostSignificantBits() * 0xC2B2AE3D27D4EB4FL
                ^ second.value().getLeastSignificantBits();
        mixed ^= mixed >>> 31;
        mixed *= 0x94D049BB133111EBL;
        mixed ^= mixed >>> 29;
        int roll = (int) Math.floorMod(mixed, 100L);
        return roll < FRIENDS_IN_100 ? FRIENDS : roll < FRIENDS_IN_100 + RIVALS_IN_100 ? RIVALS : NONE;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
