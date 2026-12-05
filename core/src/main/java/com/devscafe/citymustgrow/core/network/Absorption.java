package com.devscafe.citymustgrow.core.network;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Village;

/**
 * What a village buys of a lot a caravan brings (R1.30): as much as it wants and can pay for, at a
 * price that falls as its stock rises. What it does not buy goes back with the caravan. The market
 * itself lives behind this port ({@code core.app.MarketAbsorption}).
 */
public interface Absorption {

    /** How many units the destination bought and what it paid, in emeralds. */
    record Outcome(long units, long emeralds) {

        public static final Outcome NOTHING = new Outcome(0, 0);
    }

    /** Whether the good is priced at all (a good with no price is not bought, it is a gift). */
    boolean priced(ResourceId good);

    /** What {@code buyer} would buy of {@code lot} units of {@code good}, and pay. */
    Outcome offer(Village buyer, ResourceId good, long lot);

    /** What {@code buyer} would pay for exactly {@code units} units. */
    long value(Village buyer, ResourceId good, long units);
}
