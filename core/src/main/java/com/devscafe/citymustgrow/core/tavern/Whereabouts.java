package com.devscafe.citymustgrow.core.tavern;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * Where the world's free companions are this week (decision tavernas-e-mercenarios §5): each in one
 * tavern of the world, drawn from the world's seed, the week and who they are, so every player finds
 * them in the same place and they move on the next week. A tavern seats at most {@link #PER_TAVERN};
 * one whose tavern is full tries the next ones in turn, and is on the road if all are. One a player
 * has is in no tavern.
 */
public final class Whereabouts {

    /** The most companions one tavern seats in a week. */
    public static final int PER_TAVERN = 2;
    private static final long WHEREABOUTS = 0x57484552L;

    private Whereabouts() {
    }

    /** By tavern (its village), the free companions sitting there this week, in their ids' order. */
    public static Map<VillageId, List<Companion>> of(Collection<Companion> companions, Set<String> taken,
                                                     Collection<VillageId> taverns, long worldSeed, long week) {
        var seats = new TreeMap<VillageId, List<Companion>>();
        var order = taverns.stream().distinct().sorted().toList();
        if (order.isEmpty()) {
            return seats;
        }
        companions.stream()
                .filter(companion -> !taken.contains(companion.id()))
                .sorted(Comparator.comparing(Companion::id))
                .forEach(companion -> seat(companion, order, seats, worldSeed, week));
        seats.replaceAll((village, sitting) -> List.copyOf(sitting));
        return seats;
    }

    /** Where {@code companion} sits this week, if anywhere. */
    public static Optional<VillageId> of(Companion companion, Collection<Companion> companions, Set<String> taken,
                                         Collection<VillageId> taverns, long worldSeed, long week) {
        return of(companions, taken, taverns, worldSeed, week).entrySet().stream()
                .filter(entry -> entry.getValue().contains(companion))
                .map(Map.Entry::getKey)
                .findFirst();
    }

    private static void seat(Companion companion, List<VillageId> order, Map<VillageId, List<Companion>> seats,
                             long worldSeed, long week) {
        int first = SimRandom.seeded(worldSeed ^ WHEREABOUTS).fork(companion.id().hashCode()).fork(week).nextInt(order.size());
        for (int step = 0; step < order.size(); step++) {
            var tavern = order.get((first + step) % order.size());
            var sitting = seats.computeIfAbsent(tavern, village -> new ArrayList<>());
            if (sitting.size() < PER_TAVERN) {
                sitting.add(companion);
                return;
            }
        }
    }
}
