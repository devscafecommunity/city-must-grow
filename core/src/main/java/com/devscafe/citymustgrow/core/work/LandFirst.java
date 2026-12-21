package com.devscafe.citymustgrow.core.work;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/**
 * The land before the stalls: a village whose grown-ups all have a trade of their own (a vanilla
 * village taken in, where everyone came with a workstation) would have nobody to fell, quarry or
 * farm, nothing to build with, no house for anyone new, and stand still forever. So each land trade
 * the village wants and nobody holds takes one craftsman: someone of that trade itself first (a
 * farmer to the fields), then someone whose trade another still keeps (the second fisherman), then
 * the first there is. The trades the village cannot govern without (its librarian decides what to
 * build, its cartographer sites it) are kept: their last one never goes. One per empty trade only: as the village grows, its newcomers take up the rest,
 * and a drafted craftsman goes back to the stall when the land no longer needs them.
 */
public final class LandFirst {

    /** Someone at a trade of their own ({@code trade}), who could be sent to the land. */
    public record Craftsman<W>(W who, ResourceId trade) {
    }

    private LandFirst() {
    }

    /**
     * @param wanted    land trades the village wants, in priority order
     * @param held      how many hold each land trade now
     * @param craftsmen grown-ups at a trade of their own, most preferred first
     * @return who leaves their trade for which land trade, in the order the craftsmen came
     */
    public static <W> Map<W, ResourceId> draft(Map<ResourceId, Integer> wanted, Map<ResourceId, Integer> held,
                                              List<Craftsman<W>> craftsmen) {
        return draft(wanted, held, craftsmen, Set.of());
    }

    /** The same, never sending away the last of a trade in {@code kept}. */
    public static <W> Map<W, ResourceId> draft(Map<ResourceId, Integer> wanted, Map<ResourceId, Integer> held,
                                              List<Craftsman<W>> craftsmen, Set<ResourceId> kept) {
        var spare = new ArrayList<>(craftsmen);
        var chosen = new LinkedHashMap<W, ResourceId>();
        wanted.forEach((job, count) -> {
            if (count <= 0 || held.getOrDefault(job, 0) > 0) {
                return;
            }
            pick(spare, job, kept).ifPresent(craftsman -> {
                spare.remove(craftsman);
                chosen.put(craftsman.who(), job);
            });
        });
        var ordered = new LinkedHashMap<W, ResourceId>();
        craftsmen.stream().map(Craftsman::who).filter(chosen::containsKey)
                .forEach(who -> ordered.put(who, chosen.get(who)));
        return ordered;
    }

    private static <W> Optional<Craftsman<W>> pick(List<Craftsman<W>> spare, ResourceId job, Set<ResourceId> kept) {
        Predicate<Craftsman<W>> keptByAnother = craftsman -> spare.stream()
                .filter(other -> other.trade().equals(craftsman.trade())).count() > 1;
        Predicate<Craftsman<W>> free = craftsman -> !kept.contains(craftsman.trade()) || keptByAnother.test(craftsman);
        Predicate<Craftsman<W>> sameTrade = craftsman -> craftsman.trade().equals(job);
        Predicate<Craftsman<W>> anyone = craftsman -> true;
        return List.of(sameTrade, keptByAnother, anyone).stream()
                .flatMap(preference -> spare.stream().filter(free).filter(preference).findFirst().stream())
                .findFirst();
    }
}
