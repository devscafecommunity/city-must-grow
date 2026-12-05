package com.devscafe.citymustgrow.core.defense;

import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.ToIntBiFunction;

/**
 * Neighbouring villages lend guards to one in trouble. Recomputed every step from scratch (no state
 * to keep or lose): a village needs help while its alarm sounds or it knows of more threats than it
 * has guards of its own; calm villages within {@code radius} that have at least two guards lend
 * one each (the hired guard nearest the village in need), up to {@link #MAX_PER_VILLAGE}. When the
 * trouble is over the loan simply stops and the guard walks home with its village's orders.
 * Only friends help: a lender needs at least {@code minAffinity} with the village in need (Phase 5
 * relations), and the dearest friends come first.
 */
public final class Reinforcements {

    /** At most this many borrowed guards per village in need. */
    public static final int MAX_PER_VILLAGE = 2;

    /**
     * One village as the defense sees it before lending.
     *
     * @param hired       its hired guards, the only ones it may lend (natural golems stay put)
     * @param ownGuards   all its guards, hired or not, not counting any it borrows
     * @param knownThreats threats its guards know of
     */
    public record Post(VillageId village, Position rally, List<Actor> hired, int ownGuards, int knownThreats,
                       boolean alarmed) {

        public Post {
            hired = List.copyOf(hired);
        }

        boolean needsHelp() {
            return alarmed || knownThreats > ownGuards;
        }

        boolean calm() {
            return !alarmed && knownThreats == 0;
        }
    }

    private Reinforcements() {
    }

    /** Lent guard id → village it goes to help; any neighbour helps. */
    public static Map<UUID, VillageId> plan(List<Post> posts, int radius) {
        return plan(posts, radius, (one, other) -> 0, 0);
    }

    /** Lent guard id → village it goes to help, among neighbours with at least {@code minAffinity}. */
    public static Map<UUID, VillageId> plan(List<Post> posts, int radius, ToIntBiFunction<VillageId, VillageId> affinity,
                                            int minAffinity) {
        long reach = (long) radius * radius;
        var byId = new TreeMap<VillageId, Post>();
        posts.forEach(post -> byId.put(post.village(), post));
        var lent = new LinkedHashMap<VillageId, Integer>();
        var loans = new TreeMap<UUID, VillageId>();
        for (var needy : byId.values()) {
            if (!needy.needsHelp()) {
                continue;
            }
            var lenders = byId.values().stream()
                    .filter(lender -> !lender.village().equals(needy.village()))
                    .filter(Post::calm)
                    .filter(lender -> lender.ownGuards() - lent.getOrDefault(lender.village(), 0) >= 2)
                    .filter(lender -> lender.rally().horizontalDistanceSquared(needy.rally()) <= reach)
                    .filter(lender -> affinity.applyAsInt(lender.village(), needy.village()) >= minAffinity)
                    .sorted(Comparator.comparingInt((Post lender) -> -affinity.applyAsInt(lender.village(), needy.village()))
                            .thenComparingLong(lender -> lender.rally().horizontalDistanceSquared(needy.rally()))
                            .thenComparing(Post::village))
                    .toList();
            int received = 0;
            for (var lender : lenders) {
                if (received == MAX_PER_VILLAGE || lent.getOrDefault(lender.village(), 0) > 0) {
                    continue;
                }
                var guard = lender.hired().stream()
                        .filter(candidate -> !loans.containsKey(candidate.id()))
                        .min(Comparator.comparingLong((Actor candidate) -> candidate.position().distanceSquared(needy.rally()))
                                .thenComparing(Actor::id));
                if (guard.isPresent()) {
                    loans.put(guard.get().id(), needy.village());
                    lent.merge(lender.village(), 1, Integer::sum);
                    received++;
                }
            }
        }
        return loans;
    }
}
