package com.devscafe.citymustgrow.core.bandit;

import com.devscafe.citymustgrow.core.kernel.SimRandom;

/**
 * Which villages round a hideout are raided (decision bandidos-e-desvantagem §5): once a night,
 * each village within the raid radius rolls, likelier the nearer it is. Young villages are spared.
 */
public final class HutRaids {

    private static final long SALT = 0x7261_6964L;

    private HutRaids() {
    }

    /** A village {@code distance} blocks from a hideout: its chance of a raid tonight. */
    public static double chance(double distance, BanditSettings settings) {
        if (distance >= settings.raidRadius()) {
            return 0;
        }
        return settings.raidPermille() / 1000.0 * (1 - Math.max(0, distance) / settings.raidRadius());
    }

    /**
     * Whether the hideout {@code hut} raids the village {@code village} on {@code day}: the village
     * is {@code ageDays} old, {@code distance} blocks off.
     */
    public static boolean raids(long seed, long hut, long village, long day, double distance, long ageDays,
                                BanditSettings settings) {
        return settings.enabled() && ageDays >= settings.villageGraceDays()
                && SimRandom.seeded(seed ^ SALT).fork(hut).fork(village).fork(day).chance(chance(distance, settings));
    }
}
