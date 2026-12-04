package com.devscafe.citymustgrow.core.defense;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Village;

/**
 * When a village hires a guard (an iron golem), paying the iron it is made of from its stock: one
 * guard per {@code villagersPerGuard} villagers, at most {@code maxGuards}, and at most one hire
 * per {@code cooldownTicks} so a guard lost far away is not paid for twice in a row.
 */
public record GuardRecruitment(ResourceId currency, long cost, int villagersPerGuard, int maxGuards, long cooldownTicks) {

    public static final ResourceId IRON = ResourceId.parse("iron_ingot");
    /** Four iron blocks, as a golem is built by hand. */
    public static final long IRON_COST = 36;
    public static final int MAX_GUARDS = 3;
    public static final int VILLAGERS_PER_GUARD = 6;
    /** One Minecraft day. */
    public static final long HIRE_COOLDOWN_TICKS = 24_000;

    public static GuardRecruitment defaults() {
        return new GuardRecruitment(IRON, IRON_COST, VILLAGERS_PER_GUARD, MAX_GUARDS, HIRE_COOLDOWN_TICKS);
    }

    public int wanted(int population) {
        return Math.min(maxGuards, population / villagersPerGuard);
    }

    /** Pays for a new guard if the village needs one and can afford it; true if it did. */
    public boolean tryHire(Village village, int guards, long ticksSinceLastHire) {
        return guards < wanted(village.population())
                && ticksSinceLastHire >= cooldownTicks
                && village.stockpile().tryWithdraw(currency, cost);
    }
}
