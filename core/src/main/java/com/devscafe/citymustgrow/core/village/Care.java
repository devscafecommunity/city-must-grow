package com.devscafe.citymustgrow.core.village;

import com.devscafe.citymustgrow.core.kernel.GameTime;

/**
 * Villagers looking after each other. In the morning, with no threat about, an iron golem worn by
 * the night and the blacksmith go to meet each other, and the smith mends it whole with iron
 * ingots from the stock (each one {@link #REPAIR_HEALTH} health, as a player's would), once a day. A wounded villager goes to the cleric,
 * who heals it, once a day.
 */
public final class Care {

    /** What an iron ingot mends on a golem, as in vanilla. */
    public static final float REPAIR_HEALTH = 25;
    /** Mornings run from sunrise to this time of day. */
    public static final long MORNING_END = 4_000;

    private Care() {
    }

    public static boolean isMorning(long dayTime) {
        return Math.floorMod(dayTime, GameTime.TICKS_PER_DAY) < MORNING_END;
    }

    /** A golem missing at least half a repair's worth of health is worth mending. */
    public static boolean needsRepair(float health, float maxHealth) {
        return health <= maxHealth - REPAIR_HEALTH / 2;
    }

    /** The iron ingots that mend the golem whole: one per {@link #REPAIR_HEALTH} missing, rounded up. */
    public static int ingotsToMend(float health, float maxHealth) {
        float missing = Math.max(0, maxHealth - health);
        return (int) Math.ceil(missing / REPAIR_HEALTH);
    }

    /** A villager missing at least a heart goes to the cleric. */
    public static boolean isWounded(float health, float maxHealth) {
        return health <= maxHealth - 2;
    }

    /** Whether someone last cared for on {@code lastDay} (negative: never) may be again on {@code today}. */
    public static boolean due(long lastDay, long today) {
        return lastDay < today;
    }
}
