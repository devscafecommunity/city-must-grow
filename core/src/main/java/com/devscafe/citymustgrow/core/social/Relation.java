package com.devscafe.citymustgrow.core.social;

/**
 * How one person of a village stands with one player, from −100 to 100; 0 for a stranger. It does
 * not fade: the village remembers (decision conversas-e-relacoes).
 *
 * @param value      the relation
 * @param lastTalk   the last day the player talked with them; −1 for never
 * @param giftDay    the day of the last gift
 * @param giftsToday gifts given on {@code giftDay}
 */
public record Relation(int value, long lastTalk, long giftDay, int giftsToday) {

    public static final int MIN = -100;
    public static final int MAX = 100;
    /** Talking alone raises a relation up to here, a point on the first talk of each day. */
    public static final int TALK_CAP = 15;

    public static final Relation STRANGER = new Relation(0, -1, -1, 0);

    public Relation {
        value = Math.clamp(value, MIN, MAX);
        giftsToday = Math.max(0, giftsToday);
    }

    public Band band() {
        return Band.of(value);
    }

    /** Moved by {@code delta}, within the bounds. */
    public Relation moved(int delta) {
        return new Relation(value + delta, lastTalk, giftDay, giftsToday);
    }

    /** The player talked with them on {@code day}: the first talk of a day is worth a point, up to {@link #TALK_CAP}. */
    public Relation talked(long day) {
        int gain = day != lastTalk && value < TALK_CAP ? 1 : 0;
        return new Relation(value + gain, day, giftDay, giftsToday);
    }

    /**
     * A gift worth {@code worth} on {@code day}: the n-th gift of a day is worth 1/n of itself (a
     * gift they dislike counts whole, whenever it comes).
     */
    public Relation gifted(int worth, long day) {
        int before = day == giftDay ? giftsToday : 0;
        int gain = worth <= 0 ? worth : worth / (before + 1);
        return new Relation(value + gain, lastTalk, day, before + 1);
    }

    /** What a gift worth {@code worth} would move the relation by on {@code day}. */
    public int giftGain(int worth, long day) {
        return gifted(worth, day).value - value;
    }
}
