package com.devscafe.citymustgrow.core.party;

import com.devscafe.citymustgrow.core.kernel.SimRandom;

/**
 * Prisoners (decision mestre-da-caravana §5), after Mount &amp; Blade's: a bandit beaten to a third
 * of their health by a player who carries the caravan master (or by their retinue) may give in
 * instead of fighting to the death; more readily when their band has broken and before a leader.
 * Whether one gives in is drawn once, from the world's seed and who they are: hitting again does not
 * draw again. The party keeps a few, more with Leadership; each can be released, ransomed for
 * emeralds (Trade sells dearer) or won over to join as a mercenary of their own troop (Leadership
 * and days in bonds help; asked once a day).
 */
public final class Captivity {

    /** A beaten bandit's chance to give in, in percent. */
    public static final int BASE_SURRENDER = 35;
    /** And this more when their band has broken and runs. */
    public static final int BROKEN = 25;
    /** And this more for each level of the player's Leadership. */
    public static final int SURRENDER_PER_LEADERSHIP = 2;
    /** Never more than this: some fight to the last. */
    public static final int MOST_SURRENDER = 90;
    /** Prisoners kept with no Leadership. */
    public static final int BASE_CAP = 3;
    /** A prisoner's chance to join, in percent. */
    public static final int BASE_RECRUIT = 10;
    public static final int RECRUIT_PER_LEADERSHIP = 3;
    public static final int RECRUIT_PER_DAY = 5;
    public static final int MOST_RECRUIT = 60;
    /** What a prisoner of each tier (1..6) is worth, in emeralds. */
    private static final int[] RANSOM = {0, 4, 9, 16, 25, 36, 50};
    /** Trade sells a prisoner dearer, a percent per level, up to this. */
    public static final int MOST_HAGGLED = 30;
    private static final int PERCENT = 100;
    private static final int LEVELS_PER_PRISONER = 2;
    /** Beaten: at or under this part of their health. */
    private static final int BEATEN_PARTS = 3;
    private static final long SURRENDER_SALT = 0x5355_5252L;
    private static final long RECRUIT_SALT = 0x4A4F_494EL;

    private Captivity() {
    }

    /** Whether one of {@code health} out of {@code maxHealth} is beaten enough to give in: alive, at a third or less. */
    public static boolean beaten(double health, double maxHealth) {
        return health > 0 && health * BEATEN_PARTS <= maxHealth;
    }

    /** A beaten bandit's chance to give in to a player of {@code leadership}, their band {@code broken} or not. */
    public static int surrenderChance(int leadership, boolean broken) {
        int chance = BASE_SURRENDER + (broken ? BROKEN : 0) + SURRENDER_PER_LEADERSHIP * Math.max(0, leadership);
        return Math.min(MOST_SURRENDER, chance);
    }

    /** Whether the bandit {@code who} gives in at {@code chance} percent in the world of {@code seed}: the same every time. */
    public static boolean surrenders(long seed, long who, int chance) {
        return SimRandom.seeded(seed ^ SURRENDER_SALT).fork(who).nextInt(PERCENT) < chance;
    }

    /** How many prisoners a player of {@code leadership} keeps. */
    public static int cap(int leadership) {
        return BASE_CAP + Math.max(0, leadership) / LEVELS_PER_PRISONER;
    }

    /** What a prisoner of {@code tier} fetches for a player of {@code trade}, rounded down. */
    public static int ransom(int tier, int trade) {
        int base = RANSOM[Math.clamp(tier, 1, RANSOM.length - 1)];
        return base * (PERCENT + Math.clamp(trade, 0, MOST_HAGGLED)) / PERCENT;
    }

    /** A prisoner's chance to join a player of {@code leadership} after {@code daysHeld} in bonds. */
    public static int recruitChance(int leadership, long daysHeld) {
        long chance = BASE_RECRUIT + (long) RECRUIT_PER_LEADERSHIP * Math.max(0, leadership)
                + RECRUIT_PER_DAY * Math.max(0, Math.min(daysHeld, MOST_RECRUIT));
        return (int) Math.min(MOST_RECRUIT, chance);
    }

    /** Whether the prisoner {@code id} joins when asked on {@code day} at {@code chance} percent: the same all that day. */
    public static boolean recruits(long seed, String id, long day, int chance) {
        return SimRandom.seeded(seed ^ RECRUIT_SALT).fork(id.hashCode()).fork(day).nextInt(PERCENT) < chance;
    }
}
