package com.devscafe.citymustgrow.core.formation;

/** Where a class of troops goes. */
public enum Movement {
    /** Formed up behind their leader, and after him wherever he goes. */
    FOLLOW,
    /** Formed up on the ground held, whatever their leader does. */
    HOLD,
    /** Out of formation, each at the nearest foe. */
    CHARGE
}
