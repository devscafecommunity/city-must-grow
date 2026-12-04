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

    /** Loses {@code emeralds} of standing at once (theft): points may go below zero. */
    public Standing penalize(long emeralds, long today) {
        var settled = settle(today);
        return new Standing(settled.points - emeralds, settled.pending, Math.max(settled.day, today));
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
