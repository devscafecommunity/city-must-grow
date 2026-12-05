package com.devscafe.citymustgrow.core.kernel;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collector;
import java.util.stream.Collectors;

/**
 * Collectors that keep the stream's order. {@code Ordered.toSet()} and {@code toMap()} build
 * hash collections, whose iteration order depends on the hash codes (and so on the run), and the
 * simulation must come out the same however it is replayed: the core uses these instead
 * (an architecture rule keeps it that way).
 */
public final class Ordered {

    private Ordered() {
    }

    /** Like {@link Collectors#toSet()}, in encounter order. */
    public static <T> Collector<T, ?, Set<T>> toSet() {
        return Collectors.toCollection(LinkedHashSet::new);
    }

    /** Like {@link Collectors#toMap(Function, Function)} (duplicate keys are an error), in encounter order. */
    public static <T, K, V> Collector<T, ?, Map<K, V>> toMap(Function<? super T, ? extends K> key,
                                                              Function<? super T, ? extends V> value) {
        return Collectors.toMap(key, value, (first, second) -> {
            throw new IllegalStateException("duplicate key in " + first + " and " + second);
        }, LinkedHashMap::new);
    }
}
