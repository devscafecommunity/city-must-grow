package com.devscafe.citymustgrow.core.chronicle;

import java.util.Objects;

/**
 * One of the village's people who died this day: their name, whether they fell defending it, and
 * how ({@code cause}): an entity id ({@code minecraft:zombie}) for one killed by a foe, else one of
 * {@link #FALL}, {@link #WATER}, {@link #FIRE}, {@link #HUNGER} or {@link #MISFORTUNE}.
 */
public record Fallen(String name, boolean guard, String cause) {

    public static final String FALL = "fall";
    public static final String WATER = "water";
    public static final String FIRE = "fire";
    public static final String HUNGER = "hunger";
    public static final String MISFORTUNE = "misfortune";

    public Fallen {
        Objects.requireNonNull(name, "name");
        cause = cause == null || cause.isBlank() ? MISFORTUNE : cause;
    }

    /** Whether a foe killed them ({@code cause} is an entity id). */
    public boolean byFoe() {
        return cause.indexOf(':') > 0;
    }
}
