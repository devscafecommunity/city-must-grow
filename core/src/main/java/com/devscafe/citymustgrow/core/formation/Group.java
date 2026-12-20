package com.devscafe.citymustgrow.core.formation;

import java.util.Optional;

/** Who an order is given to: everyone, or one class of troops (Mount &amp; Blade's F-keys). */
public enum Group {
    ALL(Optional.empty()),
    INFANTRY(Optional.of(TroopClass.INFANTRY)),
    RANGED(Optional.of(TroopClass.RANGED)),
    CAVALRY(Optional.of(TroopClass.CAVALRY));

    private final Optional<TroopClass> only;

    Group(Optional<TroopClass> only) {
        this.only = only;
    }

    /** Whether soldiers of {@code troopClass} hear an order to this group. */
    public boolean includes(TroopClass troopClass) {
        return only.map(troopClass::equals).orElse(true);
    }
}
