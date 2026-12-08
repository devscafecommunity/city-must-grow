package com.devscafe.citymustgrow.core.village;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * What threatened the village lately, counted day by day: hostiles its watch saw, hostiles its
 * guards killed, villagers killed and buildings damaged. A village reads the last
 * {@link #WINDOW_DAYS} days of each ({@link #recent}): that is how hard its need for security
 * presses, so a village that was attacked defends itself, and one left in peace for a few days
 * goes back to its other works. Days older than {@link #DAYS_KEPT} are forgotten.
 */
public final class Incidents {

    /** A village looks at this many days, today included. */
    public static final int WINDOW_DAYS = 3;
    public static final int DAYS_KEPT = 7;

    public enum Kind {
        /** A hostile came into the sight of the village's watch. */
        HOSTILES_SEEN("hostiles_seen"),
        /** A guard of the village killed a hostile. */
        HOSTILES_KILLED("hostiles_killed"),
        /** A villager was killed in the village. */
        VILLAGERS_KILLED("villagers_killed"),
        /** A building was found damaged after an attack. */
        BUILDINGS_DAMAGED("buildings_damaged");

        private final String key;

        Kind(String key) {
            this.key = key;
        }

        /** The name it is saved under, and of the metric that reads it. */
        public String key() {
            return key;
        }

        public static java.util.Optional<Kind> of(String key) {
            return java.util.Arrays.stream(values()).filter(kind -> kind.key.equals(key)).findFirst();
        }
    }

    /** How many of {@code kind} on {@code day}: the saved form. */
    public record Count(long day, Kind kind, long amount) {
    }

    private final TreeMap<Long, Map<Kind, Long>> days = new TreeMap<>();

    /** {@code amount} more of {@code kind} on {@code day}. */
    public void record(long day, Kind kind, long amount) {
        if (amount <= 0) {
            return;
        }
        days.computeIfAbsent(day, fresh -> new TreeMap<>()).merge(kind, amount, Long::sum);
        days.headMap(days.lastKey() - DAYS_KEPT, true).clear();
    }

    /** How many of {@code kind} in the {@link #WINDOW_DAYS} days up to {@code today}. */
    public long recent(Kind kind, long today) {
        return days.subMap(today - WINDOW_DAYS, false, today, true).values().stream()
                .mapToLong(counted -> counted.getOrDefault(kind, 0L))
                .sum();
    }

    /** Oldest day first. */
    public List<Count> counts() {
        var counts = new ArrayList<Count>();
        days.forEach((day, counted) -> counted.forEach((kind, amount) -> counts.add(new Count(day, kind, amount))));
        return List.copyOf(counts);
    }

    void restore(List<Count> saved) {
        days.clear();
        saved.forEach(count -> record(count.day(), count.kind(), count.amount()));
    }
}
