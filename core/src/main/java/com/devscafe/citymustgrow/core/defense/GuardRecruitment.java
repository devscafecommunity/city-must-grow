package com.devscafe.citymustgrow.core.defense;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Village;

/**
 * When a village hires a guard, paying its gear from its stock: one guard per
 * {@code villagersPerGuard} villagers, at most {@code maxGuards}, and at most one hire per
 * {@code cooldownTicks} so a guard lost far away is not paid for twice in a row.
 *
 * <p>Common guards are actors of the {@code persona} (R3.23): the adapter falls back to an iron
 * golem only when no such persona is loaded. Golems as elite infantry come later (R3.33).
 */
public record GuardRecruitment(ResourceId currency, long cost, int villagersPerGuard, int maxGuards, long cooldownTicks,
                               ResourceId persona) {

    public static final ResourceId IRON = ResourceId.parse("iron_ingot");
    /** An iron sword (2), an iron helmet (5), a shield (1) and the rest of the kit: well below a golem's 36. */
    public static final long IRON_COST = 12;
    public static final ResourceId GUARD_PERSONA = ResourceId.parse("citymustgrow:guard");
    public static final int MAX_GUARDS = 3;
    public static final int VILLAGERS_PER_GUARD = 6;
    /** One Minecraft day. */
    public static final long HIRE_COOLDOWN_TICKS = 24_000;

    public static GuardRecruitment defaults() {
        return new GuardRecruitment(IRON, IRON_COST, VILLAGERS_PER_GUARD, MAX_GUARDS, HIRE_COOLDOWN_TICKS, GUARD_PERSONA);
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
