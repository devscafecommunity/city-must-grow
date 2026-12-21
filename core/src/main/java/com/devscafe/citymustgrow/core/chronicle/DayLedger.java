package com.devscafe.citymustgrow.core.chronicle;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * What a village saw in one of its days, kept as it happens so the day can be told at its end:
 * its worst {@link Sky}, the foes its watch saw ({@code foes}, by entity id) and whether they came
 * by night, how many of them its guards struck down ({@code repelled}), who of its people fell
 * ({@code fallen}, in the order they fell), and how it fared the last time it was looked at
 * ({@code condition}, a {@link com.devscafe.citymustgrow.core.village.Condition} key, and
 * {@code population}). Immutable: each fact makes a new ledger.
 *
 * @param seen whether anyone looked at the village that day (a day of which nothing is known has no sky)
 */
public record DayLedger(long day, boolean seen, Sky sky, Map<String, Long> foes, boolean night, long repelled,
                        List<Fallen> fallen, String condition, int population) {

    /** Fallen kept per day; more are not named (the census still counts them). */
    public static final int MAX_FALLEN = 24;
    /** Foe kinds kept per day. */
    public static final int MAX_FOE_KINDS = 12;

    public DayLedger {
        foes = Map.copyOf(new TreeMap<>(foes));
        fallen = List.copyOf(fallen);
        condition = condition == null ? "" : condition;
    }

    /** A day nothing is known of yet. */
    public static DayLedger of(long day) {
        return new DayLedger(day, false, Sky.CLEAR, Map.of(), false, 0, List.of(), "", -1);
    }

    /** The foes in id order (the map's own order is not kept by {@link Map#copyOf}). */
    public TreeMap<String, Long> foesInOrder() {
        return new TreeMap<>(foes);
    }

    /** The village was looked at under {@code weather}: the day keeps the worst. */
    public DayLedger under(Sky weather) {
        return new DayLedger(day, true, seen ? sky.worst(weather) : weather, foes, night, repelled, fallen, condition,
                population);
    }

    /** {@code count} more of the foe {@code kind} came into sight, by night or not. */
    public DayLedger sighted(String kind, long count, boolean byNight) {
        if (count <= 0 || (!foes.containsKey(kind) && foes.size() >= MAX_FOE_KINDS)) {
            return this;
        }
        var more = new TreeMap<>(foes);
        more.merge(kind, count, Long::sum);
        return new DayLedger(day, seen, sky, more, night || byNight, repelled, fallen, condition, population);
    }

    /** The guards struck down {@code count} more foes. */
    public DayLedger repelled(long count) {
        return count <= 0 ? this
                : new DayLedger(day, seen, sky, foes, night, repelled + count, fallen, condition, population);
    }

    /** One of the village's people fell. */
    public DayLedger fell(Fallen who) {
        if (fallen.size() >= MAX_FALLEN) {
            return this;
        }
        var more = new ArrayList<>(fallen);
        more.add(who);
        return new DayLedger(day, seen, sky, foes, night, repelled, more, condition, population);
    }

    /** How the village fared when last looked at. */
    public DayLedger faring(String now, int people) {
        return new DayLedger(day, seen, sky, foes, night, repelled, fallen, now, people);
    }

    /** How many foes came, all kinds together. */
    public long foeCount() {
        return foes.values().stream().mapToLong(Long::longValue).sum();
    }
}
