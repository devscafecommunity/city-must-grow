package com.devscafe.citymustgrow.core.governance;

/**
 * What a king may decree: for some days, it moves the people's contentment and changes what the
 * ills of a bad reign may do. One at a time.
 *
 * <ul>
 *   <li>{@link #FEAST}: a day of feasting, paid with a day of the village's food: much joy.</li>
 *   <li>{@link #RATIONING}: the bread is counted: grumbling, but hunger is felt less and nobody
 *       starves to death of a famine while it lasts.</li>
 *   <li>{@link #MARTIAL_LAW}: the guards keep order: fear, but no riot, and a revolt is put down
 *       if the village has the guards for it.</li>
 * </ul>
 */
public enum Decree {
    FEAST(1, 12),
    RATIONING(5, -2),
    MARTIAL_LAW(3, -4);

    private final int days;
    private final int mood;

    Decree(int days, int mood) {
        this.days = days;
        this.mood = mood;
    }

    /** How many days the decree holds. */
    public int days() {
        return days;
    }

    /** What it does to contentment each day it holds. */
    public int mood() {
        return mood;
    }
}
