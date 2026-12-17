package com.devscafe.citymustgrow.core.defense;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Walking a round. The route is a suggestion, not a rail (sixth playtest: guards stood for good at
 * a point of their round they had no way to): a walker makes for its next point, and one it comes
 * no nearer to in {@link #PATIENCE_TICKS} is left out of everybody's rounds for
 * {@link #AVOID_TICKS}, and the walker goes on to the one after. A walker that had to leave out
 * {@link #MAX_SKIPS} points in a row stops trying for {@link #BREAK_TICKS} and strolls about as it
 * pleases, which takes it out of whatever corner it was in, then joins the round again where it is.
 */
public final class Rounds {
    /** A walker this close to its point (on the map: x and z) has passed it. */
    public static final int ARRIVED = 3;
    /** A walker that came no nearer its point in this long (five seconds) has no way there. */
    public static final long PATIENCE_TICKS = 100;
    /** A point left out stays out this long (two minutes): by then the way may be clear, or the route new. */
    public static final long AVOID_TICKS = 2_400;
    public static final int MAX_SKIPS = 3;
    public static final long BREAK_TICKS = 200;
    /** A walker this far from its point (pulled away by a fight) joins the round again where it stands. */
    static final int REJOIN = 32;

    private record Leg(Position waypoint, int skips) {
    }

    private final Map<UUID, Leg> legs = new LinkedHashMap<>();
    private final Map<UUID, Long> onBreakUntil = new LinkedHashMap<>();
    private final Map<Position, Long> avoidedUntil = new LinkedHashMap<>();
    private final Progress progress = new Progress();

    /**
     * The point of {@code route} the walker standing {@code here} should make for now, going
     * {@code direction} (+1 or -1); empty when it should take a break from the round.
     */
    public Optional<Position> next(UUID walker, Position here, List<Position> route, int direction, long now) {
        avoidedUntil.values().removeIf(until -> until <= now || until > now + AVOID_TICKS);
        var open = route.stream().filter(point -> !avoidedUntil.containsKey(point)).toList();
        Long breakUntil = onBreakUntil.get(walker);
        if (breakUntil != null && breakUntil > now && breakUntil <= now + BREAK_TICKS) {
            return Optional.empty();
        }
        onBreakUntil.remove(walker);
        if (open.isEmpty()) {
            // Nothing of the round can be walked right now: no point in standing at it.
            legs.remove(walker);
            return Optional.empty();
        }
        var leg = legs.get(walker);
        if (leg == null || !open.contains(leg.waypoint())
                || leg.waypoint().horizontalDistanceSquared(here) > (long) REJOIN * REJOIN) {
            leg = new Leg(Routes.next(open, here, direction), leg == null ? 0 : leg.skips());
        }
        if (leg.waypoint().horizontalDistanceSquared(here) <= (long) ARRIVED * ARRIVED) {
            leg = new Leg(after(open, leg.waypoint(), direction), 0);
        } else if (progress.stalled(walker, leg.waypoint(), Math.sqrt(leg.waypoint().horizontalDistanceSquared(here)),
                now, PATIENCE_TICKS)) {
            avoidedUntil.put(leg.waypoint(), now + AVOID_TICKS);
            int skips = leg.skips() + 1;
            var left = open.stream().filter(point -> !avoidedUntil.containsKey(point)).toList();
            if (skips >= MAX_SKIPS || left.isEmpty()) {
                legs.remove(walker);
                progress.forget(walker);
                onBreakUntil.put(walker, now + BREAK_TICKS);
                return Optional.empty();
            }
            leg = new Leg(after(open, leg.waypoint(), direction, left), skips);
            // The count for the new point starts now, not at the walker's next step.
            progress.stalled(walker, leg.waypoint(), Math.sqrt(leg.waypoint().horizontalDistanceSquared(here)), now,
                    PATIENCE_TICKS);
        }
        legs.put(walker, leg);
        return Optional.of(leg.waypoint());
    }

    /** The points left out of the rounds right now: nobody found a way to them. */
    public List<Position> avoided() {
        return List.copyOf(avoidedUntil.keySet());
    }

    /** Forgets the walkers that are gone. */
    public void keepOnly(Set<UUID> walkers) {
        legs.keySet().retainAll(walkers);
        onBreakUntil.keySet().retainAll(walkers);
        progress.keepOnly(walkers);
    }

    private static Position after(List<Position> route, Position waypoint, int direction) {
        return after(route, waypoint, direction, route);
    }

    /** The first point after {@code waypoint} along {@code route}, going {@code direction}, that is one of {@code wanted}. */
    private static Position after(List<Position> route, Position waypoint, int direction, List<Position> wanted) {
        int from = route.indexOf(waypoint);
        var candidates = new ArrayList<Position>();
        for (int step = 1; step <= route.size(); step++) {
            candidates.add(route.get(Math.floorMod(from + step * direction, route.size())));
        }
        return candidates.stream().filter(wanted::contains).findFirst().orElse(waypoint);
    }
}
