package com.devscafe.citymustgrow.core.village;

/**
 * How the village has fared over time (decision {@code historia-das-vilas.md} §4): the day it was
 * founded, the highest level it ever reached, how many days in a row it was seen short of its own
 * level, and how many days in a row it lived through hard times (prosperity below what its level
 * expects).
 *
 * <p>Days short of the level count once per village day, and only on days somebody looked: a
 * village nobody watches cannot be judged by what only the world shows (its guards, its wall).
 */
public final class Fortune {

    /** No day judged, or founded, that anyone knows of. */
    public static final long NEVER = Long.MIN_VALUE;

    /** The saved form; {@code founded} is {@link #NEVER} for a village saved before it was kept. */
    public record State(int peak, int shortDays, long judgedDay, int hardDays, long founded) {

        public static final State NEW = new State(VillageLevel.HAMLET, 0, NEVER, 0, NEVER);

        /** Founded long ago, as far as anyone knows. */
        public State(int peak, int shortDays, long judgedDay, int hardDays) {
            this(peak, shortDays, judgedDay, hardDays, NEVER);
        }

        public State {
            peak = Math.max(VillageLevel.HAMLET, peak);
            shortDays = Math.max(0, shortDays);
            hardDays = Math.max(0, hardDays);
        }
    }

    private int peak = VillageLevel.HAMLET;
    private int shortDays;
    private long judgedDay = NEVER;
    private int hardDays;
    private long founded = NEVER;

    /** The day the village was founded; empty for one founded before the day was kept. */
    public java.util.OptionalLong founded() {
        return founded == NEVER ? java.util.OptionalLong.empty() : java.util.OptionalLong.of(founded);
    }

    /** The village was founded on {@code day}. */
    void foundedOn(long day) {
        founded = day;
    }

    /** The highest level the village ever reached: what its works keep the style of. */
    public int peak() {
        return peak;
    }

    /** The village stands at {@code level} now: the peak follows it up, never down. */
    void reached(int level) {
        peak = Math.max(peak, level);
    }

    /** Days, in a row, the village was seen short of what its level asks. */
    public int shortDays() {
        return shortDays;
    }

    /**
     * The village's level was looked at on {@code day}, and its requirements {@code held} or not.
     * Each day counts once, however often it is looked at. Returns the days short in a row.
     */
    public int judge(long day, boolean held) {
        if (day != judgedDay) {
            judgedDay = day;
            shortDays = held ? 0 : shortDays + 1;
        }
        return shortDays;
    }

    /** The village fell a level: the count starts again for the level below. */
    void fell() {
        shortDays = 0;
    }

    /** Days, in a row, of hard times. */
    public int hardDays() {
        return hardDays;
    }

    /** One more day of hard times; returns how many in a row. */
    public int hardDay() {
        hardDays = hardDays == Integer.MAX_VALUE ? hardDays : hardDays + 1;
        return hardDays;
    }

    /** A day that was not hard; returns how many hard days in a row it ended (0 if none). */
    public int easyDay() {
        int ended = hardDays;
        hardDays = 0;
        return ended;
    }

    State state() {
        return new State(peak, shortDays, judgedDay, hardDays, founded);
    }

    void restore(State saved) {
        peak = saved.peak();
        shortDays = saved.shortDays();
        judgedDay = saved.judgedDay();
        hardDays = saved.hardDays();
        founded = saved.founded();
    }
}
