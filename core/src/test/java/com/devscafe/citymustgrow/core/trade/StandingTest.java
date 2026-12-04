package com.devscafe.citymustgrow.core.trade;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class StandingTest {

    private final MarketTerms terms = MarketTerms.DEFAULT;

    @Test
    void reputation_earned_today_only_counts_from_tomorrow() {
        var standing = Standing.NEW.earn(800, 3);

        assertThat(standing.bonusBasisPoints(terms, 3)).isZero();
        assertThat(standing.bonusBasisPoints(terms, 4)).isEqualTo(100);
    }

    @Test
    void several_trades_on_one_day_count_together_the_next_day() {
        var standing = Standing.NEW.earn(400, 3).earn(400, 3).earn(80, 5);

        assertThat(standing.points()).isEqualTo(800);
        assertThat(standing.pending()).isEqualTo(80);
        assertThat(standing.bonusBasisPoints(terms, 6)).isEqualTo(110);
    }

    @Test
    void the_bonus_is_capped_both_ways() {
        assertThat(new Standing(1_000_000, 0, 0).bonusBasisPoints(terms, 1)).isEqualTo(terms.maxBonusBasisPoints());
        assertThat(new Standing(-1_000_000, 0, 0).bonusBasisPoints(terms, 1)).isEqualTo(-terms.maxBonusBasisPoints());
    }

    @Test
    void standing_with_allies_counts_too_but_never_past_the_cap() {
        var terms = MarketTerms.DEFAULT;
        var standing = new Standing(80, 0, 0);

        assertThat(standing.bonusBasisPoints(terms, 1, 800)).isGreaterThan(standing.bonusBasisPoints(terms, 1));
        assertThat(standing.bonusBasisPoints(terms, 1, 1_000_000)).isEqualTo(terms.maxBonusBasisPoints());
        assertThat(Standing.NEW.bonusBasisPoints(terms, 1, -1_000_000)).isEqualTo(-terms.maxBonusBasisPoints());
    }
}
