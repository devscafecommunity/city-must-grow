package com.devscafe.citymustgrow.core.chronicle;

import java.util.Locale;
import java.util.Map;

/**
 * The voice a day is told in, by how the village fared: a thriving one is hopeful, a struggling one
 * weary, and an abandoned one has only the wind to speak of it.
 */
public enum Tone {
    THRIVING, STEADY, STRUGGLING, ABANDONED;

    /** The tone of each {@link com.devscafe.citymustgrow.core.village.Condition} key; any other is steady. */
    private static final Map<String, Tone> BY_CONDITION = Map.of(
            "flourishing", THRIVING,
            "stable", STEADY,
            "diminished", STRUGGLING,
            "declining", STRUGGLING,
            "in_crisis", STRUGGLING);

    /** The tone of a village in {@code condition} with {@code population} people; nobody left is abandoned. */
    public static Tone of(String condition, int population) {
        return population == 0 ? ABANDONED : BY_CONDITION.getOrDefault(condition, STEADY);
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
