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
        assertThat(standing.bonusBasisPoints(terms, 6)).isEqualTo(109); // 800 faded by 4 first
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

    @Test
    void a_good_name_fades_slowly_toward_neutral_and_never_below() {
        assertThat(new Standing(10_000, 0, 0).settle(1).points()).isEqualTo(9_950);
        assertThat(new Standing(10_000, 0, 0).settle(139).points()).isBetween(4_800L, 5_200L);
        assertThat(new Standing(3, 0, 0).settle(10).points()).isZero();
        assertThat(new Standing(10_000, 0, 0).settle(100_000).points()).isZero();
    }

    @Test
    void a_bad_name_is_forgiven_faster_than_a_good_one_fades() {
        long debtLeft = -new Standing(-10_000, 0, 0).settle(30).points();
        long goodLeft = new Standing(10_000, 0, 0).settle(30).points();

        assertThat(debtLeft).isPositive().isLessThan(goodLeft);
        assertThat(new Standing(-10_000, 0, 0).settle(5_000).points()).isZero();
        assertThat(new Standing(-5, 0, 0).untrusted(0)).isTrue();
        assertThat(new Standing(-5, 0, 0).untrusted(20)).isFalse();
    }

    @Test
    void standing_is_bounded_both_ways() {
        assertThat(Standing.NEW.penalize(10 * Standing.LIMIT, 1).points()).isEqualTo(-Standing.LIMIT);
        assertThat(Standing.NEW.earn(10 * Standing.LIMIT, 1).settle(2).points()).isEqualTo(Standing.LIMIT);
    }

    @Test
    void settling_twice_on_one_day_changes_nothing() {
        var once = new Standing(1_000, 50, 0).settle(7);

        assertThat(once.settle(7)).isEqualTo(once);
    }
}
