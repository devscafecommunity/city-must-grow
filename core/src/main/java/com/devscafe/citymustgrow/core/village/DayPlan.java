package com.devscafe.citymustgrow.core.village;

/**
 * What the village's people do at each hour of the day (decision vida-social-e-gente-propria §4,
 * the routine of our own villagers): vanilla's villager schedule, kept so the village looks as it
 * always did, morning to night. Times are the world's time of day, 0..23999 (0 is sunrise + 1 h).
 *
 * <ul>
 *   <li>{@link Part#WAKING} 0–2000: up and about near home;</li>
 *   <li>{@link Part#WORK} 2000–9000: at the workstation, for those with a trade;</li>
 *   <li>{@link Part#MEET} 9000–11000: at the bell, the village square;</li>
 *   <li>{@link Part#EVENING} 11000–12000: free, drifting home;</li>
 *   <li>{@link Part#SLEEP} 12000–24000: in bed.</li>
 * </ul>
 */
public final class DayPlan {

    public static final long DAY = 24_000;
    public static final long WORK_FROM = 2_000;
    public static final long MEET_FROM = 9_000;
    public static final long EVENING_FROM = 11_000;
    public static final long SLEEP_FROM = 12_000;

    public enum Part { WAKING, WORK, MEET, EVENING, SLEEP }

    private DayPlan() {
    }

    /** The part of the day at {@code dayTime} (any world time; only the time of day counts). */
    public static Part at(long dayTime) {
        long time = Math.floorMod(dayTime, DAY);
        if (time < WORK_FROM) {
            return Part.WAKING;
        }
        if (time < MEET_FROM) {
            return Part.WORK;
        }
        if (time < EVENING_FROM) {
            return Part.MEET;
        }
        if (time < SLEEP_FROM) {
            return Part.EVENING;
        }
        return Part.SLEEP;
    }

    /** The part of the day for someone with no trade: working hours are free time for them. */
    public static Part forSomeoneOfNoTrade(long dayTime) {
        var part = at(dayTime);
        return part == Part.WORK ? Part.EVENING : part;
    }
}
