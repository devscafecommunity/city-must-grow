package com.devscafe.citymustgrow.core.governance;

import java.util.List;

/**
 * How a royal village takes its king's rule, by its contentment (0 to 100), from the calmest to the
 * worst: each stage begins at its floor ({@link #of}).
 */
public enum Unrest {
    CONTENT(60),
    CALM(40),
    COMPLAINING(25),
    RIOTING(10),
    REVOLT(0);

    /** Most severe last, so a stage is the first whose floor the contentment reaches. */
    private static final List<Unrest> BY_FLOOR = List.of(values());

    private final int floor;

    Unrest(int floor) {
        this.floor = floor;
    }

    /** The least contentment of this stage. */
    public int floor() {
        return floor;
    }

    /** The stage of a village of {@code contentment}. */
    public static Unrest of(int contentment) {
        return BY_FLOOR.stream().filter(stage -> contentment >= stage.floor).findFirst().orElse(REVOLT);
    }

    /** Whether this stage is worse than {@code other}. */
    public boolean worseThan(Unrest other) {
        return ordinal() > other.ordinal();
    }
}
