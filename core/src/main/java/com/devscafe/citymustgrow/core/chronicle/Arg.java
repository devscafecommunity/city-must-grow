package com.devscafe.citymustgrow.core.chronicle;

import java.util.List;
import java.util.Map;

/**
 * A fact in a phrase, worded by the client: a number, people's names, the foes that came, a level
 * or how someone died.
 *
 * @param words   the names ({@link Kind#NAMES}), the foes' ids ({@link Kind#FOES}) or the cause ({@link Kind#CAUSE})
 * @param numbers the number ({@link Kind#NUMBER}), the level ({@link Kind#LEVEL}), how many of each foe
 *                ({@link Kind#FOES}), or how many more were not named ({@link Kind#NAMES})
 */
public record Arg(Kind kind, List<String> words, List<Long> numbers) {

    /** Names listed at most; the rest are "and N others". */
    public static final int MAX_NAMES = 6;

    public enum Kind { NUMBER, NAMES, FOES, LEVEL, CAUSE }

    public Arg {
        words = List.copyOf(words);
        numbers = List.copyOf(numbers);
    }

    public static Arg number(long amount) {
        return new Arg(Kind.NUMBER, List.of(), List.of(amount));
    }

    public static Arg level(long level) {
        return new Arg(Kind.LEVEL, List.of(), List.of(level));
    }

    /** The first {@link #MAX_NAMES} names, and how many more there were. */
    public static Arg names(List<String> names) {
        var shown = names.stream().limit(MAX_NAMES).toList();
        return new Arg(Kind.NAMES, shown, List.of((long) (names.size() - shown.size())));
    }

    /** Foes by id, how many of each, in the map's order. */
    public static Arg foes(Map<String, Long> foes) {
        return new Arg(Kind.FOES, List.copyOf(foes.keySet()), List.copyOf(foes.values()));
    }

    public static Arg cause(String cause) {
        return new Arg(Kind.CAUSE, List.of(cause), List.of());
    }
}
