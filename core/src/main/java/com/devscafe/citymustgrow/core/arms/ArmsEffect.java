package com.devscafe.citymustgrow.core.arms;

import java.util.Locale;

/** What a proficiency changes while its weapon is wielded (decision armas-e-maos §4). */
public enum ArmsEffect {
    ATTACK_SPEED(Unit.PERCENT),
    MELEE_DAMAGE(Unit.PERCENT),
    /** The share of the off-hand weapon's damage its strike deals. */
    OFF_HAND_SHARE(Unit.PERCENT),
    ARMOR(Unit.POINTS),
    KNOCKBACK_RESISTANCE(Unit.PERCENT),
    /** How much faster (and so harder) an arrow, bolt or throw leaves the weapon. */
    PROJECTILE_SPEED(Unit.PERCENT);

    /** How its values read. */
    public enum Unit { PERCENT, POINTS }

    private final Unit unit;

    ArmsEffect(Unit unit) {
        this.unit = unit;
    }

    public Unit unit() {
        return unit;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
