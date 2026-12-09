package com.devscafe.citymustgrow.core.work;

import com.devscafe.citymustgrow.core.kernel.GameTime;

/**
 * How many villagers with nothing to do take up the village's own trades. A villager unemployed
 * for {@link #IDLE_TICKS} (a day) becomes a woodcutter, then a miner, as many of each as the
 * village's level allows and its people can spare (one per {@link #PEOPLE_PER_WORKER}); then one
 * more lends the builder a hand while there are works.
 */
public final class JobQuota {

    /** A villager unemployed this long takes up a trade. */
    public static final long IDLE_TICKS = GameTime.TICKS_PER_DAY;
    public static final int PEOPLE_PER_WORKER = 6;

    private JobQuota() {
    }

    /** Woodcutters (and as many miners) for a village of this level and population. */
    public static int perTrade(int level, int population) {
        if (population <= 0) {
            return 0;
        }
        return Math.min(Math.max(1, level), Math.max(1, population / PEOPLE_PER_WORKER));
    }

    /** One extra builder while the village builds. */
    public static int extraBuilders(boolean building) {
        return building ? 1 : 0;
    }
}
