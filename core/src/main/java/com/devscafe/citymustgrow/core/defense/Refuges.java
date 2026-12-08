package com.devscafe.citymustgrow.core.defense;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Where villagers hide: in the village's houses, never out in its square (sixth playtest: running
 * to the center took them through the zombies, and left them standing in the open). The houses
 * nearest the heart of the village are its <em>keep</em>, as many as its villagers need
 * ({@link #PER_HOUSE} each): everyone makes for one of those, so the village gathers in a few
 * houses close together, where the guards hold, instead of each in the nearest hut on its edge.
 * A refuge is safe while no hostile stands within the danger radius of it. Only a village with no
 * house at all gathers at its rally point.
 */
final class Refuges {
    /** A house takes this many villagers in before the keep opens another. */
    static final int PER_HOUSE = 4;
    /** The keep is at least this many houses, when the village has them: one under siege leaves another. */
    static final int MIN_HOUSES = 2;

    private Refuges() {
    }

    /** Every refuge, the nearest the heart of the village first: its houses, or the rally point when it has none. */
    static List<Position> of(Situation situation) {
        if (situation.shelters().isEmpty()) {
            return List.of(situation.rally());
        }
        return situation.shelters().stream()
                .distinct()
                .sorted(Comparator.comparingLong((Position shelter) -> shelter.horizontalDistanceSquared(situation.rally()))
                        .thenComparing(Comparator.naturalOrder()))
                .toList();
    }

    /** The keep: the houses nearest the heart of the village, enough for all its villagers. */
    static List<Position> keep(Situation situation) {
        var refuges = of(situation);
        int wanted = Math.max(MIN_HOUSES, (situation.civilians().size() + PER_HOUSE - 1) / PER_HOUSE);
        return refuges.subList(0, Math.min(refuges.size(), wanted));
    }

    static boolean safe(Position refuge, List<Actor> hostiles, int dangerRadius) {
        return hostiles.stream().noneMatch(hostile -> hostile.isWithin(refuge, dangerRadius));
    }

    /**
     * Where {@code civilian} should hide: the safe house of the keep nearest to it; with the whole
     * keep under siege, the safe house nearest to it anywhere in the village.
     */
    static Optional<Position> safeFor(Actor civilian, Situation situation, int dangerRadius) {
        var nearest = Comparator.comparingLong((Position refuge) -> refuge.distanceSquared(civilian.position()));
        var inTheKeep = keep(situation).stream()
                .filter(refuge -> safe(refuge, situation.hostiles(), dangerRadius))
                .min(nearest);
        return inTheKeep.isPresent() ? inTheKeep : of(situation).stream()
                .filter(refuge -> safe(refuge, situation.hostiles(), dangerRadius))
                .min(nearest);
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
