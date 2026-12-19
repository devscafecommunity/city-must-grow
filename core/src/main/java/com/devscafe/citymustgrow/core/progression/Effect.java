package com.devscafe.citymustgrow.core.progression;

import java.util.Locale;

/**
 * What a perk changes (decision ficha-do-jogador §4): each system asks the sheet for the value of
 * its own effect and knows nothing of perks. {@link #XP_GAIN} counts for the perk's own skill only.
 */
public enum Effect {
    MELEE_DAMAGE(Unit.PERCENT),
    ATTACK_SPEED(Unit.PERCENT),
    MAX_HEALTH(Unit.POINTS),
    ARROW_DAMAGE(Unit.PERCENT),
    MOVEMENT_SPEED(Unit.PERCENT),
    MOUNT_SPEED(Unit.PERCENT),
    MOUNT_JUMP(Unit.PERCENT),
    GUARD_CAP(Unit.POINTS),
    PRICE(Unit.BASIS_POINTS),
    WORK_SPEED(Unit.PERCENT),
    RELATION_GAIN(Unit.PERCENT),
    XP_GAIN(Unit.PERCENT);

    /** How its values read: a percentage, plain points, or basis points (hundredths of a percent). */
    public enum Unit { PERCENT, POINTS, BASIS_POINTS }

    private final Unit unit;

    Effect(Unit unit) {
        this.unit = unit;
    }

    public Unit unit() {
        return unit;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
