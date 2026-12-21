package com.devscafe.citymustgrow.core.weapon;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * What a village's weaponsmith makes next and how its hand shows in the work (decision
 * {@code forja-e-armas} §5): first what the garrison lacks, then a small stock to sell. Its skill is
 * no draw: a better smith strikes faster, so the metal is still red at the tub, and knows the edge;
 * the quality then comes from the record of the work, as a player's does ({@link Forging}).
 */
public final class SmithOrders {

    /** Weapons the smith keeps for sale beyond what the garrison asks for. */
    public static final int SALE_STOCK = 2;
    /** The heat the smith takes a piece off the forge at: well into red, short of white. */
    public static final int TAKE_AT = 950;
    /** Ticks between two blows of a novice, and what each level takes off it, down to the master's. */
    public static final int NOVICE_BLOW_TICKS = 40;
    public static final int MASTER_BLOW_TICKS = 10;
    /** Ticks between two passes on the wheel. */
    public static final int GRIND_TICKS = 8;

    /** What a job takes from the village's stock. */
    public record Cost(long iron, long charcoal) {
    }

    private SmithOrders() {
    }

    /**
     * The next weapon to make: the first of {@code wanted} (the garrison's needs, most pressing first)
     * that no weapon of {@code held} serves, each held weapon serving one need; with all served, one of
     * {@code forSale} while fewer than {@link #SALE_STOCK} weapons are left over. Empty: nothing to do.
     */
    public static Optional<Arming> next(List<Arming> wanted, List<WeaponRecipe> held, List<Arming> forSale) {
        var left = new ArrayList<>(held);
        for (var need : wanted) {
            var serving = left.stream().filter(need::servedBy).findFirst();
            if (serving.isEmpty()) {
                return Optional.of(need);
            }
            left.remove(serving.get());
        }
        if (forSale.isEmpty() || left.size() >= SALE_STOCK) {
            return Optional.empty();
        }
        return Optional.of(forSale.get(left.size() % forSale.size()));
    }

    /** The weapon of {@code held} that serves {@code need}, the best made first. */
    public static Optional<WeaponRecipe> serving(Arming need, List<WeaponRecipe> held) {
        return held.stream().filter(need::servedBy)
                .max((one, other) -> Integer.compare(Forging.LADDER.indexOf(one.quality()), Forging.LADDER.indexOf(other.quality())));
    }

    /** Ticks between two blows of a smith of {@code level} (1 to 5). */
    public static int blowTicks(int level) {
        return NOVICE_BLOW_TICKS - (NOVICE_BLOW_TICKS - MASTER_BLOW_TICKS) * (Math.clamp(level, 1, 5) - 1) / 4;
    }

    /** Passes on the wheel a smith of {@code level} gives: a novice stops short of a keen edge. */
    public static int grindPasses(int level, Forging rules) {
        int keen = (rules.grindSweetFrom() + rules.grindSweetTo()) / 2;
        return level >= 3 ? keen : Math.max(1, rules.grindSweetFrom() - (3 - Math.max(1, level)) * 2);
    }

    /**
     * What a weapon whose head takes {@code headMetal} units costs the stock: the head's metal, one unit
     * more for a guard and a pommel when the family has them, and charcoal by how fine the metal is.
     */
    public static Cost cost(int headMetal, boolean fittings, Material material) {
        long charcoal = 1 + Math.max(0, Math.round((material.hardness() - 0.85) * 10));
        return new Cost(headMetal + (fittings ? 1 : 0), charcoal);
    }
}
