package com.devscafe.citymustgrow.core.trade;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.trade.MarketInterest.Tier;
import org.junit.jupiter.api.Test;

class MarketInterestTest {

    @Test
    void building_needs_come_first_and_earn_double() {
        var interest = MarketInterest.of(40, true, 10, 0, 3);

        assertThat(interest.tier()).isEqualTo(Tier.BUILDING);
        assertThat(interest.wanted()).isEqualTo(40);
        assertThat(interest.standingPercent()).isEqualTo(200);
    }

    @Test
    void food_earns_more_the_hungrier_the_village() {
        var starving = MarketInterest.of(0, true, 30, 0, 0);
        var fed = MarketInterest.of(0, true, 0, MarketInterest.PLENTY_OF_FOOD_DAYS, 0);
        var halfway = MarketInterest.of(0, true, 10, MarketInterest.PLENTY_OF_FOOD_DAYS / 2, 0);

        assertThat(starving.tier()).isEqualTo(Tier.FOOD);
        assertThat(starving.standingPercent()).isEqualTo(300);
        assertThat(fed.standingPercent()).isEqualTo(150);
        assertThat(halfway.standingPercent()).isEqualTo(225);
        assertThat(starving.wanted()).isEqualTo(30);
    }

    @Test
    void rare_goods_earn_up_to_three_times_by_rarity() {
        assertThat(MarketInterest.of(0, false, 0, 0, 1.5).standingPercent()).isEqualTo(200);
        assertThat(MarketInterest.of(0, false, 0, 0, 3).standingPercent()).isEqualTo(300);
        assertThat(MarketInterest.of(0, false, 0, 0, 9).standingPercent()).isEqualTo(300);
        assertThat(MarketInterest.of(0, false, 0, 0, 3).tier()).isEqualTo(Tier.RARE);
    }

    @Test
    void anything_else_earns_the_usual() {
        assertThat(MarketInterest.of(0, false, 0, 0, 0)).isEqualTo(MarketInterest.NONE);
    }

    @Test
    void the_usual_standing_is_a_base_plus_the_emeralds_never_zero() {
        assertThat(MarketInterest.NONE.standingFor(1, 0)).isEqualTo(1);
        assertThat(MarketInterest.NONE.standingFor(64, 0)).isEqualTo(4);
        assertThat(MarketInterest.NONE.standingFor(64, 10)).isEqualTo(14);
        assertThat(MarketInterest.of(5, false, 0, 0, 0).standingFor(64, 10)).isEqualTo(28);
    }
}
