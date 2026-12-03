package com.devscafe.citymustgrow.core.naming;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.village.Landscape;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Procedural village names from per-landscape vocabularies ("Pedra Alta", "Porto Névoa").
 *
 * <p>Deterministic for a given random state, and never returns a name in {@code taken}:
 * after a few random draws it falls back to numbering ("Vale Verde II").
 */
public final class VillageNamer {

    private static final int RANDOM_ATTEMPTS = 16;

    /** Word lists for one landscape. Suffixes are gender-invariant so any pair reads well. */
    public record Vocabulary(List<String> prefixes, List<String> suffixes) {

        public Vocabulary {
            prefixes = List.copyOf(prefixes);
            suffixes = List.copyOf(suffixes);
        }

        String compose(SimRandom random) {
            return prefixes.get(random.nextInt(prefixes.size())) + " " + suffixes.get(random.nextInt(suffixes.size()));
        }
    }

    private final Map<Landscape, Vocabulary> vocabularies;

    public VillageNamer(Map<Landscape, Vocabulary> vocabularies) {
        this.vocabularies = new EnumMap<>(vocabularies);
        for (Landscape landscape : Landscape.values()) {
            vocabulary(landscape);
        }
    }

    public static VillageNamer defaults() {
        return new VillageNamer(DefaultVocabularies.PORTUGUESE);
    }

    public Vocabulary vocabulary(Landscape landscape) {
        var vocabulary = vocabularies.get(landscape);
        if (vocabulary == null) {
            throw new IllegalStateException("no vocabulary for " + landscape);
        }
        return vocabulary;
    }

    public String name(Landscape landscape, SimRandom random, Set<String> taken) {
        var vocabulary = vocabulary(landscape);
        for (int attempt = 0; attempt < RANDOM_ATTEMPTS; attempt++) {
            var candidate = vocabulary.compose(random);
            if (!taken.contains(candidate)) {
                return candidate;
            }
        }
        return numbered(vocabulary.compose(random), taken);
    }

    private static String numbered(String base, Set<String> taken) {
        int ordinal = 2;
        while (taken.contains(base + " " + RomanNumerals.of(ordinal))) {
            ordinal++;
        }
        return base + " " + RomanNumerals.of(ordinal);
    }
}
