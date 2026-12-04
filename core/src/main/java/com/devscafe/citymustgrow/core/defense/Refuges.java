package com.devscafe.citymustgrow.core.defense;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Where villagers hide: the rally point (the village center, where the guards hold) and the
 * village's shelters (built houses). A refuge is safe while no hostile stands within the danger
 * radius of it; in a big village each villager runs to the nearest safe one, so the village ends up
 * with several gathering points instead of one crowded square.
 */
final class Refuges {

    private Refuges() {
    }

    /** The rally point first, then the shelters (duplicates dropped), in a stable order. */
    static List<Position> of(Situation situation) {
        var refuges = new ArrayList<Position>();
        refuges.add(situation.rally());
        situation.shelters().stream().sorted().filter(shelter -> !refuges.contains(shelter)).forEach(refuges::add);
        return refuges;
    }

    static boolean safe(Position refuge, List<Actor> hostiles, int dangerRadius) {
        return hostiles.stream().noneMatch(hostile -> hostile.isWithin(refuge, dangerRadius));
    }

    /** The safe refuge closest to {@code civilian} (ties: rally first, then position order). */
    static Optional<Position> nearestSafe(Actor civilian, Situation situation, int dangerRadius) {
        return of(situation).stream()
                .filter(refuge -> safe(refuge, situation.hostiles(), dangerRadius))
                .min(Comparator.comparingLong((Position refuge) -> refuge.distanceSquared(civilian.position())));
    }

    /**
     * Where the guards left with the villagers should stand: the refuges with the most villagers
     * sheltering there first (ties: nearest the rally point), never empty: the rally point at least.
     */
    static List<Position> holdPoints(Situation situation, List<CivilianOrder> civilians) {
        Map<Position, Long> occupancy = new LinkedHashMap<>();
        civilians.stream()
                .filter(CivilianOrder.Shelter.class::isInstance)
                .map(order -> ((CivilianOrder.Shelter) order).rally())
                .forEach(refuge -> occupancy.merge(refuge, 1L, Long::sum));
        if (occupancy.isEmpty()) {
            return List.of(situation.rally());
        }
        return occupancy.keySet().stream()
                .sorted(Comparator.comparingLong((Position refuge) -> -occupancy.get(refuge))
                        .thenComparingLong(refuge -> refuge.distanceSquared(situation.rally()))
                        .thenComparing(Comparator.naturalOrder()))
                .toList();
    }
}
