package com.devscafe.citymustgrow.core.work;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * The trades a village cannot grow without: its librarian decides what to build and its
 * cartographer sites it (no librarian or no cartographer: no work at all). Whoever takes people
 * from their trade for an office (a guard, a spotter, a builder, the land) leaves the last of each.
 * Playtest 2026-12-19: Vale do Sol's only cartographer was enlisted as a spotter, and the village
 * never built again.
 */
public final class GoverningTrades {

    public static final Set<ResourceId> TRADES = Set.of(ResourceId.parse("librarian"), ResourceId.parse("cartographer"));

    private GoverningTrades() {
    }

    /**
     * Of {@code people} (each of the trade {@code trade} gives, if any), those who may leave it: all
     * but the last of a governing trade, who stays. The order is kept.
     */
    public static <P> List<P> mayLeave(List<P> people, Function<P, Optional<ResourceId>> trade) {
        return mayLeave(people, people, trade);
    }

    /**
     * Of {@code candidates}, those who may leave their trade, counting the trades among everyone of the
     * village ({@code everyone}, the candidates among them): a librarian a player trades with still
     * keeps the post, so a second, novice librarian may go.
     */
    public static <P> List<P> mayLeave(List<P> candidates, List<P> everyone, Function<P, Optional<ResourceId>> trade) {
        var held = new LinkedHashMap<ResourceId, Integer>();
        everyone.forEach(person -> trade.apply(person).ifPresent(id -> held.merge(id, 1, Integer::sum)));
        return candidates.stream().filter(person -> trade.apply(person).filter(id -> isLast(id, held)).isEmpty()).toList();
    }

    private static boolean isLast(ResourceId trade, Map<ResourceId, Integer> held) {
        return TRADES.contains(trade) && held.getOrDefault(trade, 0) <= 1;
    }
}
