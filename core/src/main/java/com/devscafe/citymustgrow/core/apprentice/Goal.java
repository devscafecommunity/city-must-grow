package com.devscafe.citymustgrow.core.apprentice;

import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * One thing a chapter asks, met by what the player really does: {@code count} events of
 * {@code event} whose words are exactly {@code is} and whose numbers lie between {@code min} and
 * {@code max}. An event that lacks a number a goal bounds does not count.
 *
 * @param ordered whether it only counts once every goal before it in the chapter is met
 */
public record Goal(String id, String event, Map<String, String> is, Map<String, Integer> min, Map<String, Integer> max,
                   int count, boolean ordered) {

    public Goal {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(event, "event");
        is = Collections.unmodifiableMap(new TreeMap<>(is));
        min = Collections.unmodifiableMap(new TreeMap<>(min));
        max = Collections.unmodifiableMap(new TreeMap<>(max));
        if (id.isEmpty() || count <= 0) {
            throw new IllegalArgumentException("a goal needs a name and a count: " + id);
        }
    }

    /** Whether {@code done} is one of the events it asks for. */
    public boolean counts(CraftEvent done) {
        if (!event.equals(done.kind())) {
            return false;
        }
        for (var word : is.entrySet()) {
            if (!word.getValue().equals(done.text().get(word.getKey()))) {
                return false;
            }
        }
        for (var least : min.entrySet()) {
            var had = done.numbers().get(least.getKey());
            if (had == null || had < least.getValue()) {
                return false;
            }
        }
        for (var most : max.entrySet()) {
            var had = done.numbers().get(most.getKey());
            if (had == null || had > most.getValue()) {
                return false;
            }
        }
        return true;
    }
}
