package com.devscafe.citymustgrow.core.work;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.LongSupplier;

/**
 * Places workers could not reach, avoided for a while together with everything within
 * {@link #RADIUS} blocks (unreachable places come in patches: across water, up a cliff). Shared by
 * the workers of one job in one village (R1.9), so a tree the last woodcutter gave up on is not
 * walked to again by the next one, nor by the same one when its task starts over.
 */
public final class UnreachablePlaces {

    public static final int RADIUS = 3;

    private final LongSupplier clock;
    private final long avoidFor;
    /** Each place, with the time at which it may be tried again. */
    private final Map<Position, Long> until = new LinkedHashMap<>();

    /** Places avoided for {@code avoidFor} units of {@code clock} (steps, ticks). */
    public UnreachablePlaces(LongSupplier clock, long avoidFor) {
        this.clock = clock;
        this.avoidFor = avoidFor;
    }

    public void avoid(Position place) {
        until.put(place, clock.getAsLong() + avoidFor);
    }

    public boolean isAvoided(Position location) {
        long now = clock.getAsLong();
        until.values().removeIf(time -> time <= now);
        long radius = (long) RADIUS * RADIUS;
        return until.keySet().stream().anyMatch(place -> place.distanceSquared(location) <= radius);
    }

    /** Places being avoided now. */
    public int size() {
        long now = clock.getAsLong();
        until.values().removeIf(time -> time <= now);
        return until.size();
    }
}
