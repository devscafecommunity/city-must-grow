package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.app.ConstructionService.Outcome;
import com.devscafe.citymustgrow.core.cartography.Orders;
import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * How a governor's orders steer what a village builds (decision mao-do-cartografo): the pinned
 * building is tried before anything the needs ask for, and the village saves for it rather than
 * build something else; the needs are weighed in the governor's order, if one was given. The
 * village still decides only among what its growth allows ({@link #pinnable}).
 */
public final class Steering {

    private Steering() {
    }

    /** The buildings the village's growth allows now, in the order of its needs: what may be pinned. */
    public static List<ResourceId> pinnable(List<GrowthNeeds.Ranked> ranking) {
        return ranking.stream()
                .flatMap(ranked -> ranked.considered().stream())
                .filter(considered -> !considered.work() && considered.standing() == GrowthNeeds.Standing.OPEN)
                .map(GrowthNeeds.Considered::id)
                .distinct()
                .toList();
    }

    /**
     * The ranking in the governor's order: the needs the village acts on still before the rest, and
     * among them those in {@code first} in its order, the others after them as the village ranked
     * them. The ranking itself if no order was given.
     */
    public static List<GrowthNeeds.Ranked> ordered(List<GrowthNeeds.Ranked> ranking, List<ResourceId> first) {
        if (first.isEmpty()) {
            return ranking;
        }
        var indexed = new ArrayList<GrowthNeeds.Ranked>(ranking);
        Comparator<GrowthNeeds.Ranked> byOrder = Comparator.comparingInt(ranked -> {
            int at = first.indexOf(ranked.need().id());
            return at < 0 ? first.size() : at;
        });
        indexed.sort(Comparator.comparing((GrowthNeeds.Ranked ranked) -> !ranked.acts())
                .thenComparing(byOrder)
                .thenComparingInt(ranking::indexOf));
        return List.copyOf(indexed);
    }

    /** The needs' ids in the order the village weighs them under the governor's order. */
    public static List<ResourceId> needs(List<GrowthNeeds.Ranked> ranking, List<ResourceId> first) {
        return ordered(ranking, first).stream().map(ranked -> ranked.need().id()).toList();
    }

    /**
     * The village decides what to build under the governor's {@code orders}: the pinned building
     * first, if the growth allows it now (started, or saving for it: nothing else is tried); then
     * its needs as {@link VillageGrowth#grow} tries them, in the governor's order.
     */
    public static List<VillageGrowth.Attempt> grow(Village village, Progression progression, Diet diet,
                                                   ToIntFunction<Village> cartographer, VillageGrowth.Weighing weighing,
                                                   Orders orders, VillageGrowth.Starter starter) {
        if (!BuilderSlots.free(village)) {
            return List.of();
        }
        var attempts = new ArrayList<VillageGrowth.Attempt>();
        var pinned = orders.pin().flatMap(pin -> progression.building(pin.building()));
        if (pinned.isPresent()) {
            var ranking = GrowthNeeds.rank(village, progression, diet, weighing.world(), cartographer, weighing.cost(),
                    weighing.committed());
            var template = VillageGrowth.templateFor(village, pinned.get());
            if (pinnable(ranking).contains(pinned.get().id()) && template.isPresent()) {
                var outcome = starter.start(village, pinned.get(), template.get());
                attempts.add(new VillageGrowth.Attempt(pinned.get().id(), template.get(), outcome));
                if (outcome == Outcome.STARTED || outcome == Outcome.CANNOT_AFFORD) {
                    return attempts;
                }
            }
        }
        attempts.addAll(VillageGrowth.grow(village, progression, diet, cartographer, weighing, starter,
                ranking -> ordered(ranking, orders.first())));
        return attempts;
    }
}
