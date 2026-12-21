package com.devscafe.citymustgrow.core.weapon;

/**
 * What each kind of hit does (decision forja-e-armas, section 3), over vanilla's armour: one record
 * holds every number.
 *
 * @param pierceArmourIgnored the share of the target's armour a piercing hit ignores
 * @param bluntArmourIgnored  the share a blunt one ignores
 * @param bluntDamage         what a blunt head does to the family's damage (less, for the armour it ignores)
 * @param bluntKnockback      knockback a blunt weapon adds
 * @param axeShieldDamage     how many times an axe's hit wears a raised shield
 * @param axeDisableSeconds   how long an axe's hit takes a raised shield down
 */
public record HitRules(double pierceArmourIgnored, double bluntArmourIgnored, double bluntDamage, double bluntKnockback,
                       double axeShieldDamage, double axeDisableSeconds) {

    public static final HitRules DEFAULTS = new HitRules(0.35, 0.5, 0.85, 0.6, 2.0, 5.0);
    /** The tag of the parts that hew shields. */
    public static final String AXE = "axe";

    /** The share of armour a hit of {@code kind} ignores. */
    public double armourIgnored(DamageKind kind) {
        return switch (kind) {
            case CUT -> 0;
            case PIERCE -> pierceArmourIgnored;
            case BLUNT -> bluntArmourIgnored;
        };
    }

    /**
     * The damage to add to a hit of {@code damage} so that, after the target's whole armour takes its
     * share, what is left is what the hit would do against the armour less the share its kind ignores.
     * Vanilla's armour rule is not ours to change without patching the game, so the ignored armour
     * is paid in damage up front: the same result, as long as nothing else scales the hit in between.
     */
    public double bonus(DamageKind kind, double damage, double armour, double toughness) {
        double ignored = armourIgnored(kind);
        if (ignored <= 0 || armour <= 0 || damage <= 0) {
            return 0;
        }
        double wanted = afterArmour(damage, armour * (1 - ignored), toughness);
        double low = damage;
        double high = damage * 6 + 1;
        for (int step = 0; step < 40; step++) {
            double middle = (low + high) / 2;
            if (afterArmour(middle, armour, toughness) < wanted) {
                low = middle;
            } else {
                high = middle;
            }
        }
        return Math.max(0, high - damage);
    }

    /** Vanilla's armour rule ({@code CombatRules.getDamageAfterAbsorb}, without enchantments). */
    public static double afterArmour(double damage, double armour, double toughness) {
        double tough = 2 + toughness / 4;
        double worth = Math.max(armour * 0.2, Math.min(20, armour - damage / tough));
        return damage * (1 - worth / 25);
    }
}
