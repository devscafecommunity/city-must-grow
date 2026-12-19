package com.devscafe.citymustgrow.core.defense.troop;

/**
 * How a soldier gains experience (decision {@code arvores-de-tropas} §4): by the hostiles it kills
 * (more for a stronger one), by every day it serves, and by drilling at its village's strategist's
 * table. What a troop needs to be upgraded is in its data ({@link Troop#xp}).
 */
public final class Experience {

    /** Every kill is worth at least this. */
    public static final long KILL = 5;
    /** And one more for every this many points of the hostile's health (a zombie: 15, a ravager: 55). */
    public static final int HEALTH_PER_POINT = 2;
    /** A day served. */
    public static final long DAY = 10;
    /** A day drilled at the village's strategist's table, besides the day served. */
    public static final long DRILL = 10;
    /** Days served while nobody watched (the server off) count at most this many at once. */
    public static final int MAX_DAYS_AT_ONCE = 3;

    private Experience() {
    }

    /** What killing a hostile of {@code maxHealth} is worth. */
    public static long forKill(double maxHealth) {
        return KILL + Math.max(0, Math.round(maxHealth / HEALTH_PER_POINT));
    }

    /** What {@code days} served are worth, drilled ({@code table}) or not. */
    public static long forDays(long days, boolean table) {
        long counted = Math.max(0, Math.min(MAX_DAYS_AT_ONCE, days));
        return counted * (DAY + (table ? DRILL : 0));
    }
}
