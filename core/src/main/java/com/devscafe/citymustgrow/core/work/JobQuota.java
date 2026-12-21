package com.devscafe.citymustgrow.core.work;

import com.devscafe.citymustgrow.core.kernel.GameTime;

/**
 * How many villagers with nothing to do take up the village's own trades. A villager unemployed
 * for {@link #IDLE_TICKS} (a day) becomes a farmer, a woodcutter or a miner, as many of each as the
 * village's people can spare (one per {@link #PEOPLE_PER_WORKER}); then one more lends the builder a
 * hand while there are works.
 *
 * <p>The village's level ({@code level}) is a FLOOR, never a ceiling: a young or mid-level village
 * still drafts at least one of each trade per level, but a big population is never capped at its
 * level (a walled town of dozens stuck at a handful of workers was exactly this bug: {@code
 * min(level, population / PEOPLE_PER_WORKER)} let the tier choke a grown village's workforce).
 */
public final class JobQuota {

    /** A villager unemployed this long takes up a trade. */
    public static final long IDLE_TICKS = GameTime.TICKS_PER_DAY;
    public static final int PEOPLE_PER_WORKER = 6;

    private JobQuota() {
    }

    /** Farmers, woodcutters and miners for a village of this level and population (see class doc). */
    public static int perTrade(int level, int population) {
        if (population <= 0) {
            return 0;
        }
        return Math.max(Math.max(1, level), population / PEOPLE_PER_WORKER);
    }

    /** One extra builder while the village builds. */
    public static int extraBuilders(boolean building) {
        return building ? 1 : 0;
    }
}
