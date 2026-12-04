package com.devscafe.citymustgrow.core.trade;

/**
 * The market's fixed rules, in basis points (1/100 of a percent).
 *
 * @param spreadBasisPoints          the village buys below and sells above the curve by this much,
 *                                   so buying and selling straight back always loses
 * @param maxBonusBasisPoints        the most reputation can narrow (or widen) the spread; always
 *                                   below the spread, so even the best standing cannot arbitrage
 * @param emeraldsPerBonusBasisPoint emeralds of fair trade per basis point of bonus
 * @param reserveBasisPoints         share of its target stock the village never sells
 */
public record MarketTerms(int spreadBasisPoints, int maxBonusBasisPoints, long emeraldsPerBonusBasisPoint,
                          int reserveBasisPoints) {

    public static final int WHOLE = 10_000;
    public static final MarketTerms DEFAULT = new MarketTerms(1_000, 300, 8, 2_500);

    public MarketTerms {
        if (spreadBasisPoints >= WHOLE || maxBonusBasisPoints < 0 || maxBonusBasisPoints >= spreadBasisPoints) {
            throw new IllegalArgumentException("need 0 <= max bonus < spread < 100%");
        }
        if (emeraldsPerBonusBasisPoint < 1 || reserveBasisPoints < 0 || reserveBasisPoints > WHOLE) {
            throw new IllegalArgumentException("need >= 1 emerald per bonus point and a reserve within 0..100%");
        }
    }

    int clampBonus(long bonusBasisPoints) {
        return Math.clamp(bonusBasisPoints, -maxBonusBasisPoints, maxBonusBasisPoints);
    }
}
