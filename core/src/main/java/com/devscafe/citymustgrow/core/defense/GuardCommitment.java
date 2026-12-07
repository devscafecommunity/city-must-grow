package com.devscafe.citymustgrow.core.defense;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Minimum commitment for the guards' Utility AI (R3.10): a guard that took a real job (intercept a
 * threat, escort a villager, hold a refuge) keeps it for at least {@code minTicks}, even when the
 * scores shift a little and another job comes out on top, so guards do not thrash between two
 * targets. The job is dropped earlier only if it no longer exists (the threat is gone, the villager
 * left). Calm orders (rounds, rest, patrol) are never held: anything real may interrupt them.
 */
public final class GuardCommitment {

    /** Two seconds. */
    public static final long DEFAULT_MIN_TICKS = 40;

    private record Held(GuardOrder order, long since) {
    }

    private final long minTicks;
    private final Map<UUID, Held> held = new LinkedHashMap<>();
    private final Map<UUID, String> why = new LinkedHashMap<>();

    public GuardCommitment(long minTicks) {
        if (minTicks < 0) {
            throw new IllegalArgumentException("minimum commitment must be >= 0: " + minTicks);
        }
        this.minTicks = minTicks;
    }

    /** The orders to carry out: the fresh ones, except where a guard is still committed to its last job. */
    public List<GuardOrder> apply(long now, List<GuardOrder> fresh, Situation situation, List<Threat> threats) {
        var threatIds = new LinkedHashSet<UUID>();
        threats.forEach(threat -> threatIds.add(threat.id()));
        var civilianIds = new LinkedHashSet<UUID>();
        situation.civilians().forEach(civilian -> civilianIds.add(civilian.id()));
        var present = new LinkedHashSet<UUID>();
        situation.guards().forEach(guard -> present.add(guard.id()));
        held.keySet().retainAll(present);
        why.keySet().retainAll(present);

        var orders = new ArrayList<GuardOrder>();
        for (var order : fresh) {
            var previous = held.get(order.guard());
            boolean keep = previous != null && !sameJob(previous.order(), order) && isReal(previous.order())
                    && now - previous.since() < minTicks && stillExists(previous.order(), threatIds, civilianIds);
            if (keep) {
                orders.add(previous.order());
                why.put(order.guard(), "keeps " + describe(previous.order()) + " (committed for "
                        + (minTicks - (now - previous.since())) + " more ticks) over " + describe(order));
            } else {
                orders.add(order);
                if (previous == null || !sameJob(previous.order(), order)) {
                    held.put(order.guard(), new Held(order, now));
                    why.put(order.guard(), "chose " + describe(order)
                            + (previous == null ? "" : " after " + describe(previous.order())));
                } else {
                    held.put(order.guard(), new Held(order, previous.since()));
                    why.put(order.guard(), "continues " + describe(order));
                }
            }
        }
        return List.copyOf(orders);
    }

    /** Why the guard is doing what it does, as of the last step. */
    public Optional<String> why(UUID guard) {
        return Optional.ofNullable(why.get(guard));
    }

    /** The guards this commitment knows. */
    public Set<UUID> known() {
        return Set.copyOf(held.keySet());
    }

    private static boolean sameJob(GuardOrder a, GuardOrder b) {
        return switch (a) {
            case GuardOrder.Intercept first -> b instanceof GuardOrder.Intercept second && first.threat().equals(second.threat());
            case GuardOrder.Escort first -> b instanceof GuardOrder.Escort second && first.civilian().equals(second.civilian());
            case GuardOrder.HoldRally first -> b instanceof GuardOrder.HoldRally second && first.rally().equals(second.rally());
            case GuardOrder.Post first -> b instanceof GuardOrder.Post second && first.at().equals(second.at());
            case GuardOrder.Muster ignored -> b instanceof GuardOrder.Muster;
            case GuardOrder.Round ignored -> b instanceof GuardOrder.Round;
            case GuardOrder.Rest ignored -> b instanceof GuardOrder.Rest;
            case GuardOrder.Patrol ignored -> b instanceof GuardOrder.Patrol;
        };
    }

    private static boolean isReal(GuardOrder order) {
        return order instanceof GuardOrder.Intercept || order instanceof GuardOrder.Escort
                || order instanceof GuardOrder.HoldRally;
    }

    private static boolean stillExists(GuardOrder order, Set<UUID> threats, Set<UUID> civilians) {
        return switch (order) {
            case GuardOrder.Intercept intercept -> threats.contains(intercept.threat());
            case GuardOrder.Escort escort -> civilians.contains(escort.civilian());
            default -> true;
        };
    }

    private static String describe(GuardOrder order) {
        return switch (order) {
            case GuardOrder.Intercept intercept -> "intercept " + intercept.threat();
            case GuardOrder.Escort escort -> "escort " + escort.civilian();
            case GuardOrder.HoldRally hold -> "hold " + hold.rally();
            case GuardOrder.Post post -> "post at " + post.at();
            case GuardOrder.Muster muster -> "muster at " + muster.point();
            case GuardOrder.Round round -> "round to " + round.waypoint();
            case GuardOrder.Rest rest -> "rest at " + rest.at();
            case GuardOrder.Patrol ignored -> "patrol";
        };
    }
}
