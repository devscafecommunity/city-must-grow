package com.devscafe.citymustgrow.core.trade;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;
import org.junit.jupiter.api.Test;

/** What a travelling merchant charges a village for goods brought to its stock (decision village-progression §15). */
class MarketOrderCostTest {

    private final Market market = new Market(new PriceList(List.of()), MarketTerms.DEFAULT);
    private final PriceCurve curve = new PriceCurve(0.25, 400);

    @Test
    void the_merchant_charges_the_curve_plus_his_markup() {
        // 64 units onto a stock of 400 are worth 200·ln(1.08) = 15.39 emeralds on the curve; +50% is 23.09, rounded up.
        assertThat(market.orderCost(curve, 400, 64, 5_000)).isEqualTo(24);
        assertThat(market.orderCost(curve, 400, 64, 0)).isEqualTo(16);
    }

    @Test
    void nothing_costs_nothing_and_anything_costs_an_emerald() {
        assertThat(market.orderCost(curve, 400, 0, 5_000)).isZero();
        assertThat(market.orderCost(new PriceCurve(0.01, 400), 400, 1, 0)).isEqualTo(1);
    }

    /** A player always sells the village cheaper than the merchant does: the merchant is the last resort. */
    @Property
    void the_merchant_is_dearer_than_any_player(@ForAll @LongRange(min = 0, max = 5_000) long stock,
                                               @ForAll @LongRange(min = 1, max = 2_000) long quantity,
                                               @ForAll @IntRange(min = 0, max = 20_000) int markup) {
        assertThat(market.orderCost(curve, stock, quantity, markup))
                .isGreaterThan(market.saleValue(curve, stock, quantity, MarketTerms.DEFAULT.maxBonusBasisPoints()));
    }

    @Property
    void more_units_never_cost_less(@ForAll @LongRange(min = 0, max = 5_000) long stock,
                                    @ForAll @LongRange(min = 1, max = 2_000) long quantity) {
        assertThat(market.orderCost(curve, stock, quantity + 1, 5_000)).isGreaterThanOrEqualTo(market.orderCost(curve, stock, quantity, 5_000));
    }
}
