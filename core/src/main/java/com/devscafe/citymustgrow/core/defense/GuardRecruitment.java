package com.devscafe.citymustgrow.core.defense;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * When a village hires a guard and what it pays: one guard per {@code villagersPerGuard} villagers,
 * but one per round ({@link GuardTactics#ROUND_GUARDS}) as soon as it has {@link #SETTLED_POPULATION}
 * villagers (its founding garrison, given free; a lost one is replaced and paid for), at most {@code maxGuards},
 * and at most one hire per {@code cooldownTicks} so a guard lost far away is not paid for twice.
 *
 * <p>A guard is paid with the first of the {@code prices} the stock can afford (iron, else the
 * emeralds of the treasury). A village's very first guard is raised by the villagers themselves
 * and costs nothing: a natural village has no iron, and without it it would never be defended
 * (first playtest: only the vanilla golem, never a guard).
 *
 * <p>Common guards are actors of the {@code persona} (R3.23): the adapter falls back to an iron
 * golem only when no such persona is loaded. Golems as elite infantry come later (R3.33).
 */
public record GuardRecruitment(List<Price> prices, int villagersPerGuard, int maxGuards, long cooldownTicks,
                               ResourceId persona, List<ResourceId> archetypes) {

    /** One way to pay for a guard: {@code amount} of {@code item}. */
    public record Price(ResourceId item, long amount) {

        public Price {
            Objects.requireNonNull(item, "item");
            if (amount < 0) {
                throw new IllegalArgumentException("a guard cannot cost less than nothing: " + amount);
            }
        }
    }

    public static final ResourceId IRON = ResourceId.parse("iron_ingot");
    public static final ResourceId EMERALD = ResourceId.parse("emerald");
    /** An iron sword (2), an iron helmet (5), a shield (1) and the rest of the kit: well below a golem's 36. */
    public static final long IRON_COST = 12;
    /** The same kit bought from the treasury. */
    public static final long EMERALD_COST = 6;
    public static final ResourceId GUARD_PERSONA = ResourceId.parse("citymustgrow:guard");
    public static final int MAX_GUARDS = 3;
    public static final int VILLAGERS_PER_GUARD = 6;
    /** From this many villagers on, a village wants at least one guard. */
    public static final int SETTLED_POPULATION = 2;
    /** One Minecraft day. */
    public static final long HIRE_COOLDOWN_TICKS = 24_000;

    /** Archer and heavy guard personas of the default rotation (R3.26). */
    public static final ResourceId ARCHER_PERSONA = ResourceId.parse("citymustgrow:archer");
    public static final ResourceId HEAVY_PERSONA = ResourceId.parse("citymustgrow:heavy_guard");
    /** Soldier, archer, soldier, heavy: the line a village fields as it grows. */
    public static final List<ResourceId> DEFAULT_ARCHETYPES =
            List.of(GUARD_PERSONA, ARCHER_PERSONA, GUARD_PERSONA, HEAVY_PERSONA);

    /** A single archetype: every guard is {@code persona}. */
    public GuardRecruitment(List<Price> prices, int villagersPerGuard, int maxGuards, long cooldownTicks,
                            ResourceId persona) {
        this(prices, villagersPerGuard, maxGuards, cooldownTicks, persona,
                persona.equals(GUARD_PERSONA) ? DEFAULT_ARCHETYPES : List.of(persona));
    }

    /** The persona of the next guard of a village that has {@code guards} already (R3.26). */
    public ResourceId personaFor(int guards) {
        return archetypes.get(Math.floorMod(guards, archetypes.size()));
    }

    public GuardRecruitment {
        archetypes = List.copyOf(archetypes);
        if (archetypes.isEmpty()) {
            throw new IllegalArgumentException("a guard needs at least one archetype");
        }
        prices = List.copyOf(prices);
        if (prices.isEmpty()) {
            throw new IllegalArgumentException("a guard needs at least one price");
        }
    }

    public static GuardRecruitment defaults() {
        return new GuardRecruitment(List.of(new Price(IRON, IRON_COST), new Price(EMERALD, EMERALD_COST)),
                VILLAGERS_PER_GUARD, MAX_GUARDS, HIRE_COOLDOWN_TICKS, GUARD_PERSONA);
    }

    /** A settled village keeps a guard on each of its rounds ({@link GuardTactics#ROUND_GUARDS}), more as it grows. */
    public int wanted(int population) {
        int floor = population >= SETTLED_POPULATION ? GuardTactics.ROUND_GUARDS : 0;
        return Math.min(maxGuards, Math.max(floor, population / villagersPerGuard));
    }

    /**
     * Hires a guard if the village needs one and can pay: free if it never had one, else the first
     * price it can afford, taken from the stock. Returns what was paid (to refund it if no guard
     * could be placed), or empty if no guard is hired now.
     */
    public Optional<Price> tryHire(Village village, int guards, long ticksSinceLastHire, boolean everHired) {
        if (guards >= wanted(village.population()) || ticksSinceLastHire < cooldownTicks) {
            return Optional.empty();
        }
        if (!everHired) {
            return Optional.of(new Price(prices.getFirst().item(), 0));
        }
        return prices.stream()
                .filter(price -> village.stockpile().tryWithdraw(price.item(), price.amount()))
                .findFirst();
    }
}
