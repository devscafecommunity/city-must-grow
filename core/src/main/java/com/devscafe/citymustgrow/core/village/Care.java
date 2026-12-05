package com.devscafe.citymustgrow.core.village;

import com.devscafe.citymustgrow.core.kernel.GameTime;

/**
 * Villagers looking after each other. In the morning, with no threat about, an iron golem worn by
 * the night goes to the village's blacksmith, who mends it with an iron ingot from the stock (as a
 * player would: {@link #REPAIR_HEALTH} health), once a day. A wounded villager goes to the cleric,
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

    /** A villager missing at least a heart goes to the cleric. */
    public static boolean isWounded(float health, float maxHealth) {
        return health <= maxHealth - 2;
    }

    /** Whether someone last cared for on {@code lastDay} (negative: never) may be again on {@code today}. */
    public static boolean due(long lastDay, long today) {
        return lastDay < today;
    }
}
