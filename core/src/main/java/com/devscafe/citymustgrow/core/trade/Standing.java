package com.devscafe.citymustgrow.core.trade;

/**
 * A trader's reputation with one village: emeralds of fair trade done ({@code points}), plus
 * what was earned on {@code day} ({@code pending}), which only counts from the next day. That
 * delay is what keeps splitting a lot from paying off: every lot of one day sees the same bonus.
 */
public record Standing(long points, long pending, long day) {

    public static final Standing NEW = new Standing(0, 0, 0);

    /** Standing never goes beyond this many emeralds either way (R4.9); the price bonus caps far sooner. */
    public static final long LIMIT = 100_000;
    /** Good standing fades by this share (basis points) of itself per day, at least one point. */
    public static final long FADE_BASIS_POINTS = 50;
    /** A bad name is forgiven by this share (basis points) of the debt per day, at least one point. */
    public static final long FORGIVENESS_BASIS_POINTS = 200;
    /** Days of fading worth computing one by one: after this a village has forgotten and forgiven everything. */
    private static final long MAX_DAYS = 5_000;

    /**
     * Folds what was earned on an earlier day into the points, after the old points drifted toward
     * neutral: slowly for a good name, faster for a bad one (R4.9). What was just earned does not fade yet.
     */
    public Standing settle(long today) {
        if (today <= day) {
            return this;
        }
        return new Standing(clamp(drift(points, today - day) + pending), 0, today);
    }

    /** {@code points} after {@code days} days of drifting toward zero; never crosses it. */
    static long drift(long points, long days) {
        long value = points;
        long rate = points >= 0 ? FADE_BASIS_POINTS : FORGIVENESS_BASIS_POINTS;
        for (long d = 0; d < Math.min(days, MAX_DAYS) && value != 0; d++) {
            long step = Math.max(1, Math.abs(value) * rate / 10_000);
            value = value > 0 ? Math.max(0, value - step) : Math.min(0, value + step);
        }
        return days > MAX_DAYS ? 0 : value;
    }

    private static long clamp(long points) {
        return Math.clamp(points, -LIMIT, LIMIT);
    }

    public Standing earn(long emeralds, long today) {
        var settled = settle(today);
        return new Standing(settled.points, Math.min(settled.pending + emeralds, LIMIT), Math.max(settled.day, today));
    }

    /** Loses {@code emeralds} of standing at once (theft): points may go below zero. */
    public Standing penalize(long emeralds, long today) {
        var settled = settle(today);
        return new Standing(clamp(settled.points - emeralds), settled.pending, Math.max(settled.day, today));
    }

    /** A thief: below zero, the village will not buy from this trader until it earns trust back. */
    public boolean untrusted(long today) {
        return settle(today).points < 0;
    }

    /** Price bonus today: positive narrows the spread, negative widens it. */
    public int bonusBasisPoints(MarketTerms terms, long today) {
        return bonusBasisPoints(terms, today, 0);
    }

    /**
     * Price bonus today counting {@code alliedPoints} too (the share of the trader's standing with
     * this village's allies): still within the market's bonus cap, so never an arbitrage.
     */
    public int bonusBasisPoints(MarketTerms terms, long today, long alliedPoints) {
        return terms.clampBonus((settle(today).points + alliedPoints) / terms.emeraldsPerBonusBasisPoint());
    }
}
