package com.devscafe.citymustgrow.core.apprentice;

import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Something a player did at a craft, as the rules see it: a kind ({@code forge}, {@code talk},
 * {@code deliver}), what it was in words ({@code station}, {@code result}, {@code family}) and in
 * numbers ({@code cold_blows}, {@code quality}). Each craft's side of the world raises its own.
 */
public record CraftEvent(String kind, Map<String, String> text, Map<String, Integer> numbers) {

    /** The forge's events: a step done at a station. */
    public static final String FORGE = "forge";
    /** A word with someone of the craft ({@code who}: {@code master}, {@code other_master}). */
    public static final String TALK = "talk";
    /** Work handed over ({@code to}: {@code master}, {@code armoury}). */
    public static final String DELIVER = "deliver";

    public CraftEvent {
        Objects.requireNonNull(kind, "kind");
        text = Collections.unmodifiableMap(new TreeMap<>(text));
        numbers = Collections.unmodifiableMap(new TreeMap<>(numbers));
    }

    public static CraftEvent of(String kind) {
        return new CraftEvent(kind, Map.of(), Map.of());
    }

    public CraftEvent with(String key, String value) {
        var more = new TreeMap<>(text);
        more.put(key, value == null ? "" : value);
        return new CraftEvent(kind, more, numbers);
    }

    public CraftEvent with(String key, int value) {
        var more = new TreeMap<>(numbers);
        more.put(key, value);
        return new CraftEvent(kind, text, more);
    }
}
