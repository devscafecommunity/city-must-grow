package com.devscafe.citymustgrow.core.social;

import com.devscafe.citymustgrow.core.village.InhabitantId;
import java.util.Locale;

/**
 * How someone of a village is (decision conversas-e-relacoes, dialogues): it colours how they greet,
 * what they say when there is nothing to say, and the small talk overheard. Drawn from who they are,
 * so it is theirs for life and costs nothing to keep.
 */
public enum Temper {
    /** Warm, quick to laugh. */
    CHEERFUL,
    /** Grumbles at everything, means well. */
    GRUFF,
    /** Few words, looks away. */
    SHY,
    /** Knows everyone's business and tells it. */
    CHATTY,
    /** Slow to speak, speaks in sayings. */
    WISE;

    /** The temper of {@code person}: the same every time it is asked. */
    public static Temper of(InhabitantId person) {
        long mixed = person.value().getMostSignificantBits() * 0x9E3779B97F4A7C15L ^ person.value().getLeastSignificantBits();
        mixed ^= mixed >>> 29;
        return values()[(int) Math.floorMod(mixed, (long) values().length)];
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
