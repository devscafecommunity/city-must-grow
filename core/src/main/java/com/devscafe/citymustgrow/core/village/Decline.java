package com.devscafe.citymustgrow.core.village;

/**
 * How villages decline (decision {@code historia-das-vilas.md} §4), from the server config.
 *
 * @param enabled             off: only hunger makes people leave and a level, once reached, is kept
 * @param levelFallAfterDays  days in a row seen short of its level before a village falls one
 * @param hardTimesPerLevel   the prosperity each level above the first expects: a village below
 *                            {@code (level - 1) * hardTimesPerLevel} lives through hard times, so a
 *                            hamlet never does and a city expects more than a village
 * @param graceDays           days of hard times people bear before they start to leave
 * @param leavePermille       chance, per thousand, each villager leaves on a hard day past the grace
 */
public record Decline(boolean enabled, int levelFallAfterDays, int hardTimesPerLevel, int graceDays, int leavePermille) {

    /** Twenty days short to fall a level; ten points of prosperity a level; a week of grace; 2% a day leave. */
    public static final Decline DEFAULT = new Decline(true, 20, 10, 7, 20);
    /** Villages only grow: what the mod did before villages declined. */
    public static final Decline OFF = new Decline(false, DEFAULT.levelFallAfterDays, DEFAULT.hardTimesPerLevel,
            DEFAULT.graceDays, DEFAULT.leavePermille);

    public Decline {
        if (levelFallAfterDays < 1 || hardTimesPerLevel < 0 || graceDays < 0 || leavePermille < 0 || leavePermille > 1000) {
            throw new IllegalArgumentException("need levelFallAfterDays >= 1, hardTimesPerLevel >= 0, graceDays >= 0"
                    + " and 0 <= leavePermille <= 1000: " + levelFallAfterDays + ", " + hardTimesPerLevel + ", "
                    + graceDays + ", " + leavePermille);
        }
    }

    /** The prosperity below which a village of {@code level} lives through hard times; 0 for a hamlet. */
    public int hardBelow(int level) {
        return Math.max(0, level - VillageLevel.HAMLET) * hardTimesPerLevel;
    }

    /** Whether a village of {@code level} and {@code prosperity} lives through hard times. */
    public boolean hard(int level, int prosperity) {
        return enabled && prosperity < hardBelow(level);
    }

    public double leaveChance() {
        return leavePermille / 1000.0;
    }
}
