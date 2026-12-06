package com.devscafe.citymustgrow.core.contract;

/**
 * How a contract grows (R1.23): it earns XP by trading, like a villager, and its level follows the
 * villager thresholds (10, 70, 150, 250 XP for levels 2 to 5). It never grows past the level of the
 * best craftsman of its good: XP stops just short of the next level while the village has no better
 * one. A higher level makes more trades a day, up to three times as many at the top.
 */
public final class ContractLevel {

    public static final int MIN = 1;
    public static final int MAX = 5;
    /** XP a trade earns. */
    public static final long XP_PER_TRADE = 1;
    /** XP needed for each level, as for a villager ({@code VillagerData}). */
    private static final long[] THRESHOLDS = {0, 10, 70, 150, 250};

    private ContractLevel() {
    }

    /** The level {@code xp} reaches, from 1 to 5. */
    public static int of(long xp) {
        int level = MIN;
        while (level < MAX && xp >= THRESHOLDS[level]) {
            level++;
        }
        return level;
    }

    /** XP at which {@code level} starts. */
    public static long threshold(int level) {
        return THRESHOLDS[clamp(level) - 1];
    }

    /** XP at which the level after {@code level} starts; for the top level, its own start. */
    public static long next(int level) {
        int clamped = clamp(level);
        return clamped == MAX ? THRESHOLDS[MAX - 1] : THRESHOLDS[clamped];
    }

    /**
     * XP after earning {@code amount} under a craftsman of level {@code cap}: never enough to pass that
     * level (XP the contract already has is kept, even if a better craftsman died since).
     */
    public static long gain(long xp, long amount, int cap) {
        long ceiling = clamp(cap) == MAX ? THRESHOLDS[MAX - 1] : THRESHOLDS[clamp(cap)] - 1;
        return Math.max(xp, Math.min(xp + Math.max(0, amount), ceiling));
    }

    /** The level a contract works at: its own, but never above the best craftsman's. */
    public static int working(long xp, int cap) {
        return Math.min(of(xp), clamp(cap));
    }

    /** Trades a day at {@code level}: the base at level 1, then half the base more each level (3x at level 5). */
    public static int dailyTrades(int level, int base) {
        return base * (clamp(level) + 1) / 2;
    }

    private static int clamp(int level) {
        return Math.max(MIN, Math.min(MAX, level));
    }
}
