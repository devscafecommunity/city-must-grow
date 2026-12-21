package com.devscafe.citymustgrow.core.defense;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BooleanSupplier;

/**
 * When a village enlists a guard and what it pays. Guards come from the village's own people: a
 * grown villager takes up the office and becomes a guard actor, still counted in the census, so a
 * village never has more guards than {@link #serving} of its people allow (at most one in
 * {@link #SHARE}). A village keeps a guard on each round ({@link GuardTactics#ROUND_GUARDS}), as far
 * as its people allow, as soon as it has {@link #SETTLED_POPULATION} people: its founding garrison,
 * given free; a lost one is replaced and paid for. Beyond that it hires one more
 * only while its needs ask for more guards ({@code citymustgrow:guards}, the answer of its need for
 * security), never past {@code maxGuards}, and at most one hire per {@code cooldownTicks} so a
 * guard lost far away is not paid for twice.
 *
 * <p>A guard is paid with the first of the {@code prices} the stock can afford (iron, else the
 * emeralds of the treasury). A village's very first guard is raised by the villagers themselves
 * and costs nothing: a natural village has no iron, and without it it would never be defended
 * (first playtest: only the vanilla golem, never a guard).
 *
 * <p>Common guards are actors of the {@code persona} (R3.23): the adapter falls back to an iron
 * golem only when no such persona is loaded. Golems as elite infantry come later (R3.33).
 */
public record GuardRecruitment(List<Price> prices, int maxGuards, long cooldownTicks,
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
    /** No village has more guards than this, whatever its needs say (what its watch commands at once). */
    public static final int MAX_GUARDS = 8;
    /** From this many people on, a village wants at least one guard. */
    public static final int SETTLED_POPULATION = 2;
    /** At most one in this many of a village's people serve as guards: the rest live as villagers. */
    public static final int SHARE = 2;
    /**
     * The most guards a village with a strategist's table may field, by its level (hamlet first):
     * without the table it keeps only its founding garrison.
     */
    public static final List<Integer> BY_LEVEL = List.of(4, 5, 6, 7, 8, 8);
    /** One Minecraft day. */
    public static final long HIRE_COOLDOWN_TICKS = 24_000;

    /** Archer and heavy guard personas of the default rotation (R3.26). */
    public static final ResourceId ARCHER_PERSONA = ResourceId.parse("citymustgrow:archer");
    public static final ResourceId HEAVY_PERSONA = ResourceId.parse("citymustgrow:heavy_guard");
    /** Soldier, archer, soldier, heavy: the line a village fields as it grows. */
    public static final List<ResourceId> DEFAULT_ARCHETYPES =
            List.of(GUARD_PERSONA, ARCHER_PERSONA, GUARD_PERSONA, HEAVY_PERSONA);

    /**
     * Emeralds a player pays, out of their own purse, to hire a guard of {@code archetype} outright
     * when the village lacks one but has none to spare on its own ("muralhas e guardas"): any troop
     * the village could field may be hired this way, at its own price — a cheap recruit, a dearer
     * archer, the dearest heavy guard, paid for the kit it already wears.
     */
    public static final Map<ResourceId, Long> EMERALD_PRICES = Map.of(
            GUARD_PERSONA, 6L,
            ARCHER_PERSONA, 10L,
            HEAVY_PERSONA, 16L);

    /** What hiring a guard of {@code archetype} outright costs in emeralds: the plain guard's price for an unlisted one. */
    public static long emeraldPrice(ResourceId archetype) {
        return EMERALD_PRICES.getOrDefault(archetype, EMERALD_PRICES.get(GUARD_PERSONA));
    }

    /** A single archetype: every guard is {@code persona}. */
    public GuardRecruitment(List<Price> prices, int maxGuards, long cooldownTicks, ResourceId persona) {
        this(prices, maxGuards, cooldownTicks, persona,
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
                MAX_GUARDS, HIRE_COOLDOWN_TICKS, GUARD_PERSONA);
    }

    /** The most guards {@code population} people can field: one in {@link #SHARE}, never past {@code maxGuards}. */
    public int serving(int population) {
        return serving(population, 0);
    }

    /**
     * As {@link #serving(int)}, with a commander whose leadership adds {@code extra} to the most a
     * village fields (decision ficha-do-jogador §4): still never more than one in {@link #SHARE}.
     */
    public int serving(int population, int extra) {
        return population >= SETTLED_POPULATION ? Math.min(maxGuards + Math.max(0, extra), population / SHARE) : 0;
    }

    /**
     * The most guards the village may field now: as many as its people allow ({@link #serving}), and
     * with a strategist's table ({@code table}) as many as its level allows ({@link #BY_LEVEL}), without
     * one only its garrison. Guards come from the table: the founding garrison is raised without it.
     */
    public int cap(int population, int level, boolean table) {
        return cap(population, level, table, 0);
    }

    /**
     * As {@link #cap(int, int, boolean)}, with a commander at the table whose leadership adds
     * {@code extra} guards to the level's cap and to the most (decision ficha-do-jogador §4).
     */
    public int cap(int population, int level, boolean table, int extra) {
        int more = Math.max(0, extra);
        int byLevel = BY_LEVEL.get(Math.max(0, Math.min(BY_LEVEL.size() - 1, level - 1))) + more;
        return Math.min(serving(population, more), table ? Math.min(maxGuards + more, byLevel) : garrison(population));
    }

    /** The guards a village keeps whatever its needs say: one on each round, as far as its people allow. */
    public int garrison(int population) {
        return Math.min(serving(population), GuardTactics.ROUND_GUARDS);
    }

    /**
     * The guards a village with {@code guards} wants now: its garrison, and one more than it has
     * while its needs ask for {@code more}.
     */
    public int wanted(int population, int guards, boolean more) {
        return Math.min(serving(population), Math.max(garrison(population), more ? guards + 1 : 0));
    }

    /**
     * Hires a guard if the village wants one and can pay: free if it never had one, else the first
     * price it can afford, taken from the stock. {@code more} says whether its needs ask for more
     * guards (asked only when the garrison is whole and the hiring pace allows). Returns what was
     * paid (to refund it if no guard could be placed), or empty if no guard is hired now.
     */
    public Optional<Price> tryHire(Village village, int guards, BooleanSupplier more, long ticksSinceLastHire,
                                   boolean everHired) {
        return tryHire(village, guards, more, ticksSinceLastHire, everHired, true);
    }

    /** As above, for a village with or without a strategist's table ({@link #cap}). */
    public Optional<Price> tryHire(Village village, int guards, BooleanSupplier more, long ticksSinceLastHire,
                                   boolean everHired, boolean table) {
        return tryHire(village, guards, more, ticksSinceLastHire, everHired, table, 0);
    }

    /** As above, with a commander whose leadership adds {@code extra} to the cap ({@link #cap(int, int, boolean, int)}). */
    public Optional<Price> tryHire(Village village, int guards, BooleanSupplier more, long ticksSinceLastHire,
                                   boolean everHired, boolean table, int extra) {
        if (ticksSinceLastHire < cooldownTicks
                || guards >= cap(village.population(), com.devscafe.citymustgrow.core.village.VillageLevel.of(village), table, extra)) {
            return Optional.empty();
        }
        if (guards >= garrison(village.population()) && !more.getAsBoolean()) {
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
