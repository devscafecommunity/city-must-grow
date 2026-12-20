package com.devscafe.citymustgrow.core.formation;

/**
 * The classes of troops orders are given to (Mount &amp; Blade's: infantry, archers, cavalry), read
 * from what a soldier carries: a horse makes him cavalry (a horse archer too), a bow or crossbow on
 * foot a shooter, anything else infantry.
 */
public enum TroopClass {
    INFANTRY, RANGED, CAVALRY;

    public static TroopClass of(boolean mounted, boolean ranged) {
        return mounted ? CAVALRY : ranged ? RANGED : INFANTRY;
    }
}
