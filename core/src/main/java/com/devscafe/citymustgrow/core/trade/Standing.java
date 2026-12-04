package com.devscafe.citymustgrow.core.trade;

/**
 * A trader's reputation with one village: emeralds of fair trade done ({@code points}), plus
 * what was earned on {@code day} ({@code pending}), which only counts from the next day. That
 * delay is what keeps splitting a lot from paying off: every lot of one day sees the same bonus.
 */
public record Standing(long points, long pending, long day) {

    public static final Standing NEW = new Standing(0, 0, 0);

    /** Folds what was earned on an earlier day into the points. */
    public Standing settle(long today) {
        return today > day ? new Standing(points + pending, 0, today) : this;
    }

    public Standing earn(long emeralds, long today) {
        var settled = settle(today);
        return new Standing(settled.points, settled.pending + emeralds, Math.max(settled.day, today));
    }

    /** Price bonus today: positive narrows the spread, negative widens it. */
    public int bonusBasisPoints(MarketTerms terms, long today) {
        return terms.clampBonus(settle(today).points / terms.emeraldsPerBonusBasisPoint());
    }
}
