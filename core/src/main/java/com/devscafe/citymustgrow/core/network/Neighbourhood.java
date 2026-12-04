package com.devscafe.citymustgrow.core.network;

import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

/**
 * Which villages of a dimension are close enough to trade: every pair whose centers are at most
 * {@code radius} blocks apart (horizontally). Recomputed on demand from the villages themselves,
 * so a new or vanished village changes the graph without any bookkeeping.
 */
public record Neighbourhood(List<Lane> lanes) {

    /** Two neighbouring villages and the distance between their centers, in whole blocks. */
    public record Lane(Link link, int distance) {
    }

    public Neighbourhood {
        lanes = List.copyOf(lanes);
    }

    public static Neighbourhood of(List<Village> villages, int radius) {
        var sorted = villages.stream().sorted(Comparator.comparing(Village::id)).toList();
        long maxSquared = (long) radius * radius;
        var lanes = IntStream.range(0, sorted.size()).boxed()
                .flatMap(i -> sorted.subList(i + 1, sorted.size()).stream()
                        .filter(other -> squared(sorted.get(i), other) <= maxSquared)
                        .map(other -> new Lane(Link.between(sorted.get(i).id(), other.id()),
                                (int) Math.round(Math.sqrt(squared(sorted.get(i), other))))))
                .sorted(Comparator.comparing(Lane::link))
                .toList();
        return new Neighbourhood(lanes);
    }

    public List<VillageId> neighboursOf(VillageId village) {
        return lanes.stream()
                .filter(lane -> lane.link().involves(village))
                .map(lane -> lane.link().other(village))
                .sorted()
                .toList();
    }

    private static long squared(Village one, Village other) {
        return one.site().center().horizontalDistanceSquared(other.site().center());
    }
}
