package com.devscafe.citymustgrow.core.arms;

/** Something done with a weapon that teaches its proficiency, in hundredths of a point per unit (decision armas-e-maos §4). */
public enum Drilling {
    /** A point of damage dealt to a monster. */
    HIT(100),
    /** A monster killed. */
    KILL(1_000),
    /** A point of damage stopped by a shield. */
    BLOCKED(100);

    private final int hundredths;

    Drilling(int hundredths) {
        this.hundredths = hundredths;
    }

    public int hundredths() {
        return hundredths;
    }
}
