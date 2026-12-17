package com.devscafe.citymustgrow.core.defense;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Threats the guards cannot get at (sixth playtest: a guard stood for good where its way to a
 * zombie ended, across a river or above a pit). A guard sent after a threat that came no nearer to
 * it in {@link #PATIENCE_TICKS}, and is not fighting it already, gives it up: for
 * {@link #GIVEN_UP_TICKS} nobody is sent after that threat, unless it moves
 * ({@link #MOVED} blocks: it may be within reach now). The village still knows of it, and its
 * villagers still keep away from it. Archers are never counted: they fight from where they stand.
 */
final class Pursuit {
    /** Eight seconds: long enough for the way round a house or a wall. */
    static final long PATIENCE_TICKS = 160;
    /** Half a minute. */
    static final long GIVEN_UP_TICKS = 600;
    /** A guard this close to its threat is fighting it, not looking for a way to it. */
    static final int FIGHTING = 4;
    static final int MOVED = 6;

    private record GivenUp(Position at, long until) {
    }

    private final Progress progress = new Progress();
    private final Map<UUID, GivenUp> givenUp = new LinkedHashMap<>();

    /** The threats worth sending a guard after: those nobody gave up, or that moved since. */
    List<Threat> within(List<Threat> threats, long now) {
        var known = new LinkedHashSet<UUID>();
        threats.forEach(threat -> known.add(threat.id()));
        givenUp.keySet().retainAll(known);
        threats.forEach(threat -> {
            var gave = givenUp.get(threat.id());
            if (gave != null && (gave.until() <= now || gave.until() > now + GIVEN_UP_TICKS
                    || gave.at().distanceSquared(threat.position()) >= (long) MOVED * MOVED)) {
                givenUp.remove(threat.id());
            }
        });
        return threats.stream().filter(threat -> !givenUp.containsKey(threat.id())).toList();
    }

    /** Notes how every guard sent after a threat is doing; a threat one of them cannot get at is given up. */
    void follow(List<GuardOrder> orders, Situation situation, long now) {
        var guards = new LinkedHashMap<UUID, Actor>();
        situation.guards().forEach(guard -> guards.put(guard.id(), guard));
        progress.keepOnly(guards.keySet());
        for (var order : orders) {
            var guard = guards.get(order.guard());
            if (!(order instanceof GuardOrder.Intercept intercept) || guard == null
                    || situation.archers().contains(order.guard())
                    || guard.isWithin(intercept.at(), FIGHTING)) {
                progress.forget(order.guard());
                continue;
            }
            double distance = Math.sqrt(guard.position().distanceSquared(intercept.at()));
            if (progress.stalled(guard.id(), intercept.threat(), distance, now, PATIENCE_TICKS)) {
                givenUp.put(intercept.threat(), new GivenUp(intercept.at(), now + GIVEN_UP_TICKS));
                progress.forget(guard.id());
            }
        }
    }

    /** The threats given up right now. */
    Set<UUID> givenUp() {
        return Set.copyOf(givenUp.keySet());
    }
}
