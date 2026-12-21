package com.devscafe.citymustgrow.core.order;

/**
 * Tunables of material orders (server config {@code orders}, read each day). Time in game days.
 *
 * @param enabled           off: no village orders anything (the old behaviour)
 * @param patienceDays      days a village watches a material it lacks before it may order it
 * @param reachDays         what the village would gather within this many days, at the pace it was
 *                          seen gathering while it watched, is never bought
 * @param travelDays        days from the order to the merchant's arrival
 * @param reserveEmeralds   emeralds the village never spends on orders
 * @param weeklyUnits       units a village may order in a week; also the scale of the rising markup
 * @param weeklyEmeralds    emeralds a village may spend on orders in a week
 * @param markupBasisPoints what the merchant adds to the market's curve (1/100 of a percent)
 * @param riseBasisPoints   further markup at {@code weeklyUnits} units ordered in the week, in proportion
 *                          below it: the more a village orders, the dearer each unit
 */
public record OrderSettings(boolean enabled, int patienceDays, int reachDays, int travelDays, long reserveEmeralds,
                            long weeklyUnits, long weeklyEmeralds, int markupBasisPoints, int riseBasisPoints) {

    public static final OrderSettings DEFAULT = new OrderSettings(true, 3, 10, 2, 32, 512, 128, 5_000, 10_000);

    public OrderSettings {
        if (patienceDays < 0 || reachDays < 0 || travelDays < 1 || reserveEmeralds < 0 || weeklyUnits < 1
                || weeklyEmeralds < 0 || markupBasisPoints < 0 || riseBasisPoints < 0) {
            throw new IllegalArgumentException("orders need patience, reach, reserve, caps and markups >= 0,"
                    + " a journey of at least a day and at least one unit a week");
        }
    }

    public OrderSettings withEnabled(boolean on) {
        return new OrderSettings(on, patienceDays, reachDays, travelDays, reserveEmeralds, weeklyUnits, weeklyEmeralds,
                markupBasisPoints, riseBasisPoints);
    }

    /** The merchant's markup for a lot that brings the week's units ordered to {@code weekUnits}. */
    public long markup(long weekUnits) {
        return markupBasisPoints + riseBasisPoints * Math.max(0, weekUnits) / weeklyUnits;
    }
}
