package com.devscafe.citymustgrow.core.defense;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Whether someone walking to a goal is getting there: the nearest it has been to it, and since
 * when. It is <em>stalled</em> when it has not come a block nearer in a while: no way there, or
 * something in the way. A new goal starts a new count, and so does coming back to a goal after
 * doing something else ({@link #GAP_TICKS} without a word of it): a guard called away from its
 * round by a fight did not stand still all that time.
 */
final class Progress {
    /** Coming this much nearer counts as getting there. */
    private static final double STEP = 1.0;

    /** Longer than this between two notes and the walker was doing something else meanwhile. */
    static final long GAP_TICKS = 40;

    private record Track(Object goal, double nearest, long since, long noted) {
    }

    private final Map<UUID, Track> tracks = new LinkedHashMap<>();

    /**
     * Notes how far {@code walker} is from {@code goal} now; true when it has not come a block
     * nearer to it for {@code patience} ticks.
     */
    boolean stalled(UUID walker, Object goal, double distance, long now, long patience) {
        var track = tracks.get(walker);
        if (track == null || !track.goal().equals(goal) || now < track.noted() || now - track.noted() > GAP_TICKS
                || distance <= track.nearest() - STEP) {
            tracks.put(walker, new Track(goal, distance, now, now));
            return false;
        }
        tracks.put(walker, new Track(goal, track.nearest(), track.since(), now));
        return now - track.since() >= patience;
    }

    void forget(UUID walker) {
        tracks.remove(walker);
    }

    void keepOnly(Set<UUID> walkers) {
        tracks.keySet().retainAll(walkers);
    }
}
