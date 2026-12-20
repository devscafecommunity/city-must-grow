package com.devscafe.citymustgrow.core.defense;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Makes sure every gateway the wall leaves open has at least one guard watching it (the player's
 * fix for mobs walking in through an unwatched breach): a guard already ordered near a gate counts
 * as watching it, whatever it is doing there (holding a post on it, walking a round through it,
 * resting or holding the rally beside it); otherwise the nearest guard with nothing more urgent on
 * is turned into its sentinel ({@link GuardOrder.Post}). A guard chasing a threat, escorting a
 * villager or mustering with the squad is never pulled off that for a gate: a village with more
 * gates than spare guards leaves the rest unwatched rather than lose a real fight. The number of
 * gateways a village's wall opens is itself kept to what its guards can spare to watch
 * ({@link Walls#gatesAllowed}), so in the common case every gate gets its sentinel.
 */
public final class GateDuty {

    /** A guard's order counts as watching a gate when its point is this close to it, on the map. */
    public static final int COVER_RADIUS = 6;

    private GateDuty() {
    }

    /**
     * {@code orders} with a {@link GuardOrder.Post} added for each of {@code gates} nobody already
     * watches, taken from the nearest guard free of a real job; orders already given stand as they
     * are otherwise.
     */
    public static List<GuardOrder> apply(List<GuardOrder> orders, List<Actor> guards, List<Position> gates) {
        if (gates.isEmpty()) {
            return orders;
        }
        var byGuard = new LinkedHashMap<UUID, GuardOrder>();
        orders.forEach(order -> byGuard.put(order.guard(), order));
        var claimed = new LinkedHashSet<UUID>();
        var result = new ArrayList<>(orders);
        long reach = (long) COVER_RADIUS * COVER_RADIUS;
        for (var gate : gates.stream().sorted().toList()) {
            boolean covered = orders.stream().anyMatch(order -> positionOf(order)
                    .filter(at -> at.horizontalDistanceSquared(gate) <= reach).isPresent());
            if (covered) {
                continue;
            }
            guards.stream()
                    .filter(guard -> !claimed.contains(guard.id()))
                    .filter(guard -> !isReal(byGuard.get(guard.id())))
                    .min(Comparator.comparingLong((Actor guard) -> guard.position().horizontalDistanceSquared(gate))
                            .thenComparing(Actor::id))
                    .ifPresent(sentinel -> {
                        claimed.add(sentinel.id());
                        result.removeIf(order -> order.guard().equals(sentinel.id()));
                        result.add(new GuardOrder.Post(sentinel.id(), gate));
                    });
        }
        return List.copyOf(result);
    }

    /** A guard already on a real job (a fight, an escort, a muster) is never pulled off it for a gate. */
    private static boolean isReal(GuardOrder order) {
        return order instanceof GuardOrder.Intercept || order instanceof GuardOrder.Escort
                || order instanceof GuardOrder.Muster;
    }

    private static Optional<Position> positionOf(GuardOrder order) {
        return switch (order) {
            case GuardOrder.Intercept o -> Optional.of(o.at());
            case GuardOrder.Escort o -> Optional.of(o.at());
            case GuardOrder.HoldRally o -> Optional.of(o.rally());
            case GuardOrder.Post o -> Optional.of(o.at());
            case GuardOrder.Muster o -> Optional.of(o.point());
            case GuardOrder.Round o -> Optional.of(o.waypoint());
            case GuardOrder.Rest o -> Optional.of(o.at());
            case GuardOrder.Patrol ignored -> Optional.empty();
        };
    }
}
