package com.devscafe.citymustgrow.core.network;

import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.Collections;
import java.util.NavigableMap;
import java.util.OptionalLong;
import java.util.TreeMap;

/**
 * What the network remembers about windfalls (R1.28, R1.29): the day each leg of each route last had
 * one (the pity timer), and how many this week went to the network and to each village.
 */
public final class WindfallLog {

    /** The two legs of a route: toward the higher id, and back. */
    public record Leg(Link route, boolean outbound) implements Comparable<Leg> {

        @Override
        public int compareTo(Leg other) {
            int byRoute = route.compareTo(other.route);
            return byRoute != 0 ? byRoute : Boolean.compare(outbound, other.outbound);
        }
    }

    /** The saved form. */
    public record State(NavigableMap<Leg, Long> last, long week, int networkCount,
                        NavigableMap<VillageId, Integer> villageCount) {

        public static final State EMPTY = new State(new TreeMap<>(), Long.MIN_VALUE, 0, new TreeMap<>());

        public State {
            last = Collections.unmodifiableNavigableMap(new TreeMap<>(last));
            villageCount = Collections.unmodifiableNavigableMap(new TreeMap<>(villageCount));
        }
    }

    private final TreeMap<Leg, Long> last = new TreeMap<>();
    private final TreeMap<VillageId, Integer> villageCount = new TreeMap<>();
    private long week = Long.MIN_VALUE;
    private int networkCount;

    public static WindfallLog restore(State state) {
        var log = new WindfallLog();
        log.last.putAll(state.last());
        log.villageCount.putAll(state.villageCount());
        log.week = state.week();
        log.networkCount = state.networkCount();
        return log;
    }

    public State state() {
        return new State(last, week, networkCount, villageCount);
    }

    /** Day of the leg's last windfall, or of its first trip: the cooldown starts there. */
    public long since(Leg leg, long day) {
        return last.computeIfAbsent(leg, ignored -> day);
    }

    OptionalLong lastOf(Leg leg) {
        var day = last.get(leg);
        return day == null ? OptionalLong.empty() : OptionalLong.of(day);
    }

    /** Starts a new week's counts when the week of {@code day} is not the one counted. */
    void roll(long day) {
        long thisWeek = Math.floorDiv(day, 7);
        if (thisWeek != week) {
            week = thisWeek;
            networkCount = 0;
            villageCount.clear();
        }
    }

    int networkCount() {
        return networkCount;
    }

    int villageCount(VillageId village) {
        return villageCount.getOrDefault(village, 0);
    }

    void won(Leg leg, long day, VillageId village) {
        last.put(leg, day);
        networkCount++;
        villageCount.merge(village, 1, Integer::sum);
    }

    void forget(VillageId village) {
        villageCount.remove(village);
        last.keySet().removeIf(leg -> leg.route().involves(village));
    }
}
