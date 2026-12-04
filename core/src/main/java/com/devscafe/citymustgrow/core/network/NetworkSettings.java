package com.devscafe.citymustgrow.core.network;

/**
 * Tunables of the village network. Distances in blocks, time in game days.
 *
 * @param neighbourRadius     villages whose centers are at most this far apart trade with each other
 * @param blocksPerDay        how far a caravan travels in a day (a journey always takes at least one)
 * @param foodKeepDays        days of food a village keeps for itself before it gives any away
 * @param foodWantDays        days of food a village asks its neighbours for; below {@code foodKeepDays}
 *                            so food never bounces back and forth
 * @param materialKeep        units of each material a village keeps before it gives any away
 * @param materialWant        units of each material a village asks for; below {@code materialKeep}
 * @param baseCapacity        items a caravan carries between strangers
 * @param capacityPerAffinity extra items per point of affinity
 * @param maxAffinity         affinity cap; each delivered caravan adds one
 * @param maxCatchUpDays      at most this many network days are replayed at once, like the village simulation
 * @param plazaClearance      roads are not paved this close to a village center (its own streets live there)
 * @param roadAffinity        villages plan a road between them once their affinity reaches this (trade builds roads)
 * @param affinityDecayDays   a relation loses a point every this many days without a caravan between them
 * @param caravanLossAffinity points a relation loses when one of its caravans is attacked and robbed
 * @param mutualDefenseAffinity villages lend each other guards only from this affinity on (Phase 3)
 * @param alliedStandingBasisPoints share (1/100 %) of a player's standing with allied villages (affinity at
 *                            least {@code roadAffinity}) that also counts in a village's market (Phase 4)
 */
public record NetworkSettings(int neighbourRadius, int blocksPerDay, int foodKeepDays, int foodWantDays,
                              int materialKeep, int materialWant, int baseCapacity, int capacityPerAffinity,
                              int maxAffinity, int maxCatchUpDays, int plazaClearance, int roadAffinity,
                              int affinityDecayDays, int caravanLossAffinity, int mutualDefenseAffinity,
                              int alliedStandingBasisPoints) {

    public NetworkSettings {
        if (foodWantDays > foodKeepDays || materialWant > materialKeep) {
            throw new IllegalArgumentException("a village must keep at least what it asks for, or goods ping-pong");
        }
        if (blocksPerDay <= 0 || neighbourRadius < 0) {
            throw new IllegalArgumentException("blocksPerDay must be > 0 and neighbourRadius >= 0");
        }
        if (affinityDecayDays <= 0 || caravanLossAffinity < 0 || alliedStandingBasisPoints < 0
                || alliedStandingBasisPoints > 10_000) {
            throw new IllegalArgumentException("decay must be > 0 days, losses >= 0, allied share within 0..100%");
        }
    }

    public static NetworkSettings defaults() {
        return new NetworkSettings(512, 256, 6, 3, 64, 32, 32, 4, 100, 60, 8, 3, 7, 3, 1, 2_500);
    }

    /** Items a caravan carries between two villages with this affinity. */
    public long capacity(int affinity) {
        return baseCapacity + (long) capacityPerAffinity * affinity;
    }

    /** Whole days a caravan needs to cover {@code distance} blocks; never less than one. */
    public long travelDays(int distance) {
        return Math.max(1, (distance + blocksPerDay - 1) / blocksPerDay);
    }
}
