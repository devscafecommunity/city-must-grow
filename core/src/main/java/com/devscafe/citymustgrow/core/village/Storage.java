package com.devscafe.citymustgrow.core.village;

import com.devscafe.citymustgrow.api.ResourceId;

/**
 * How much of each good a village's stock has room for (playtest: storehouses give capacity): its
 * chest gives a base, its town hall adds to it and so does every storehouse it has built. The
 * limit is per good, so one good piling up never leaves another without room; emeralds, its
 * treasury, are not goods on a shelf and have no limit.
 *
 * <p>A village with several goods {@link #pressed nearly full} wants another storehouse.
 */
public final class Storage {

    public static final ResourceId STOREHOUSE = ResourceId.of("citymustgrow", "storehouse");
    /** What villages pay in: never limited. */
    public static final ResourceId MONEY = ResourceId.parse("emerald");

    /** Units of each good any village has room for: sixteen stacks. */
    public static final long BASE = 1_024;
    /** Units of each good its town hall adds. */
    public static final long TOWN_HALL = 1_024;
    /** Units of each good each storehouse adds. */
    public static final long PER_STOREHOUSE = 2_048;
    /** A good is nearly full from this share of its capacity on. */
    public static final int NEARLY_FULL_PERCENT = 90;

    private Storage() {
    }

    /** Units of each good the village has room for. */
    public static long capacity(Village village) {
        return BASE + TOWN_HALL * built(village, VillageTier.TOWN_HALL) + PER_STOREHOUSE * built(village, STOREHOUSE);
    }

    /** Units of {@code good} the village has room for. */
    public static long capacity(Village village, ResourceId good) {
        return good.equals(MONEY) ? Stockpile.UNLIMITED : capacity(village);
    }

    /** Whether {@code amount} of a good is close to (or over) a {@code capacity}. */
    public static boolean nearlyFull(long amount, long capacity) {
        return capacity != Stockpile.UNLIMITED && amount * 100 >= capacity * NEARLY_FULL_PERCENT;
    }

    /** How many goods of the village's stock are nearly full. */
    public static int pressed(Village village) {
        long capacity = capacity(village);
        return (int) village.stockpile().snapshot().entrySet().stream()
                .filter(held -> !held.getKey().equals(MONEY))
                .filter(held -> nearlyFull(held.getValue(), capacity))
                .count();
    }

    /** Buildings of this kind that stand (the one going up does not count yet). */
    private static long built(Village village, ResourceId building) {
        var underway = village.underway();
        return village.plan().lots().stream()
                .filter(lot -> lot.building().equals(building))
                .filter(lot -> underway.map(rising -> !rising.equals(lot)).orElse(true))
                .count();
    }
}
