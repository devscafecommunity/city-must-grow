package com.devscafe.citymustgrow.core.arms;

/**
 * The strike of the off hand (decision armas-e-maos §3): a share of the off-hand weapon's damage,
 * a few ticks after the main hand's blow, at most once per attack of the off-hand weapon.
 */
public final class OffHand {

    /** Ticks between the main hand's blow and the off hand's. */
    public static final int DELAY_TICKS = 4;
    /** The target must be this close (blocks) when the off hand strikes. */
    public static final double REACH = 4.0;
    /** The interval of a weapon with no speed at all. */
    public static final int SLOWEST = 40;
    private static final double TICKS_PER_SECOND = 20.0;
    private static final float PERCENT = 100f;

    private OffHand() {
    }

    /** Ticks one attack of a weapon of {@code attackSpeed} (attacks a second) takes. */
    public static int interval(double attackSpeed) {
        if (attackSpeed <= 0) {
            return SLOWEST;
        }
        return Math.max(1, (int) Math.ceil(TICKS_PER_SECOND / attackSpeed));
    }

    /** Whether the off hand, last struck at {@code last}, may strike at {@code now}. */
    public static boolean ready(long last, long now, int interval) {
        return last == Long.MIN_VALUE || now - last >= interval;
    }

    /** The strike's damage: {@code share} percent of the weapon's. */
    public static float damage(double weaponDamage, int share) {
        return (float) weaponDamage * share / PERCENT;
    }
}
