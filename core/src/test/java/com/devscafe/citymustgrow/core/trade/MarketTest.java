package com.devscafe.citymustgrow.core.trade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.List;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.DoubleRange;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;
import net.jqwik.api.constraints.Scale;
import net.jqwik.api.constraints.Size;
import org.junit.jupiter.api.Test;

class MarketTest {

    private static final ResourceId IRON = ResourceId.parse("iron_ingot");
    private static final int MAX_BONUS = MarketTerms.DEFAULT.maxBonusBasisPoints();
    /** Beyond the cap on purpose: callers cannot bypass the clamp. */
    private static final int ANY_BONUS = 2_000;

    private final Market market = new Market(new PriceList(List.of(new TradeGood(IRON, 0.25, 256, 16))), MarketTerms.DEFAULT);
    private final PriceCurve curve = new PriceCurve(0.25, 400);

    @Test
    void the_village_pays_less_than_it_charges_for_the_same_lot() {
        long paid = market.saleValue(curve, 400, 64, 0);
        long charged = market.purchaseCost(curve, 464, 64, 0);

        // 64 units around the target are worth ~16 emeralds: 10% spread each side
        assertThat(paid).isEqualTo(13);
        assertThat(charged).isEqualTo(17);
    }

    @Test
    void selling_ten_stacks_pays_less_per_unit_as_the_stock_fills() {
        long tenStacks = market.saleValue(curve, 0, 640, 0);

        assertThat(tenStacks).isLessThan(10 * market.saleValue(curve, 0, 64, 0));
        assertThat(tenStacks).isEqualTo(171);
    }

    @Test
    void reputation_narrows_the_spread() {
        assertThat(market.saleValue(curve, 0, 640, MAX_BONUS)).isGreaterThan(market.saleValue(curve, 0, 640, 0));
        assertThat(market.purchaseCost(curve, 640, 640, MAX_BONUS)).isLessThan(market.purchaseCost(curve, 640, 640, 0));
        assertThat(market.saleValue(curve, 0, 640, 10 * MAX_BONUS)).isEqualTo(market.saleValue(curve, 0, 640, MAX_BONUS));
    }

    @Test
    void buying_anything_costs_at_least_one_emerald() {
        var dirt = new PriceCurve(1e-9, 64); // worth less than a micro-emerald per unit

        assertThat(market.purchaseCost(dirt, 64, 1, 0)).isEqualTo(1);
        assertThat(market.purchaseCost(dirt, 64, 0, 0)).isZero();
    }

    @Test
    void the_village_buys_only_what_its_treasury_can_pay() {
        long sellable = market.sellable(curve, 0, 640, 20, 0);

        assertThat(market.saleValue(curve, 0, sellable, 0)).isLessThanOrEqualTo(20);
        assertThat(market.saleValue(curve, 0, sellable + 1, 0)).isGreaterThan(20);
        assertThat(market.saleValue(curve, 0, market.sellable(curve, 0, 640, 0, 0), 0)).isZero();
    }

    @Test
    void the_village_keeps_a_reserve_and_sells_only_what_the_buyer_can_pay() {
        long reserve = market.reserve(curve);

        assertThat(reserve).isEqualTo(100);
        assertThat(market.buyable(curve, 164, 640, 1_000, 0)).isEqualTo(64);
        assertThat(market.buyable(curve, 50, 640, 1_000, 0)).isZero();
        long affordable = market.buyable(curve, 10_000, 640, 10, 0);
        assertThat(market.purchaseCost(curve, 10_000, affordable, 0)).isLessThanOrEqualTo(10);
        assertThat(market.purchaseCost(curve, 10_000, affordable + 1, 0)).isGreaterThan(10);
    }

    @Test
    void terms_keep_the_spread_wider_than_any_reputation_bonus() {
        assertThatThrownBy(() -> new MarketTerms(300, 300, 8, 2_500)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new MarketTerms(10_000, 300, 8, 2_500)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void the_currency_itself_is_never_priced() {
        var prices = new PriceList(List.of(new TradeGood(Market.CURRENCY, 1, 64, 0), new TradeGood(IRON, 0.25, 64, 0)));

        assertThat(prices.find(Market.CURRENCY)).isEmpty();
        assertThat(prices.goods()).extracting(TradeGood::item).containsExactly(IRON);
    }

    @Property
    void buying_and_selling_straight_back_never_makes_a_profit(@ForAll @DoubleRange(min = 0.001, max = 64) @Scale(4) double base,
                                                                @ForAll @LongRange(min = 1, max = 5_000) long target,
                                                                @ForAll @LongRange(max = 20_000) long stock,
                                                                @ForAll @LongRange(min = 1, max = 2_304) long quantity,
                                                                @ForAll @IntRange(min = -ANY_BONUS, max = ANY_BONUS) int buyBonus,
                                                                @ForAll @IntRange(min = -ANY_BONUS, max = ANY_BONUS) int sellBonus) {
        var any = new PriceCurve(base, target);
        // Buying takes the stock from stock + quantity down to stock; selling back brings it up again
        // (and the other way round): both legs cover the same stretch of the curve.
        long cost = market.purchaseCost(any, stock + quantity, quantity, buyBonus);
        long resale = market.saleValue(any, stock, quantity, sellBonus);

        assertThat(resale).isLessThanOrEqualTo(cost);
    }

    @Property
    void selling_in_lots_never_pays_more_than_selling_at_once(@ForAll @DoubleRange(min = 0.001, max = 64) @Scale(4) double base,
                                                              @ForAll @LongRange(min = 1, max = 5_000) long target,
                                                              @ForAll @LongRange(max = 20_000) long stock,
                                                              @ForAll @Size(min = 1, max = 12) List<@LongRange(min = 1, max = 640) Long> lots,
                                                              @ForAll @IntRange(min = -ANY_BONUS, max = ANY_BONUS) int bonus) {
        var any = new PriceCurve(base, target);
        long paidInLots = 0;
        long at = stock;
        for (long lot : lots) {
            paidInLots += market.saleValue(any, at, lot, bonus);
            at += lot;
        }

        assertThat(paidInLots).isLessThanOrEqualTo(market.saleValue(any, stock, at - stock, bonus));
    }

    @Property
    void buying_in_lots_never_costs_less_than_buying_at_once(@ForAll @DoubleRange(min = 0.001, max = 64) @Scale(4) double base,
                                                             @ForAll @LongRange(min = 1, max = 5_000) long target,
                                                             @ForAll @Size(min = 1, max = 12) List<@LongRange(min = 1, max = 640) Long> lots,
                                                             @ForAll @IntRange(min = -ANY_BONUS, max = ANY_BONUS) int bonus) {
        var any = new PriceCurve(base, target);
        long total = lots.stream().mapToLong(Long::longValue).sum();
        long paidInLots = 0;
        long at = total;
        for (long lot : lots) {
            paidInLots += market.purchaseCost(any, at, lot, bonus);
            at -= lot;
        }

        assertThat(paidInLots).isGreaterThanOrEqualTo(market.purchaseCost(any, total, total, bonus));
    }

    @Property
    void the_most_extreme_valid_prices_never_overflow(@ForAll @DoubleRange(min = 1, max = PriceCurve.MAX_BASE_PRICE) double base,
                                                      @ForAll @LongRange(min = 1, max = PriceCurve.MAX_TARGET) long target,
                                                      @ForAll @LongRange(max = 1_000_000_000_000_000L) long stock,
                                                      @ForAll @LongRange(min = 1, max = 1_000_000) long quantity) {
        var any = new PriceCurve(base, target);

        long sale = market.saleValue(any, stock, quantity, MAX_BONUS);
        long cost = market.purchaseCost(any, stock + quantity, quantity, MAX_BONUS);

        assertThat(sale).isNotNegative().isLessThanOrEqualTo(cost);
    }

    @Test
    void the_dearest_good_in_the_largest_lot_still_fits_in_a_long() {
        var dearest = new PriceCurve(PriceCurve.MAX_BASE_PRICE, PriceCurve.MAX_TARGET);

        assertThat(market.saleValue(dearest, 0, 1_000_000, MAX_BONUS)).isPositive();
        assertThat(market.purchaseCost(dearest, 1_000_000, 1_000_000, -MAX_BONUS)).isPositive();
    }

    @Test
    void a_huge_village_still_gets_a_bounded_curve() {
        var good = new TradeGood(IRON, 0.25, PriceCurve.MAX_TARGET, PriceCurve.MAX_TARGET);

        assertThat(good.curve(Integer.MAX_VALUE).target()).isEqualTo(PriceCurve.MAX_TARGET);
        assertThatThrownBy(() -> new TradeGood(IRON, 0.25, 0, PriceCurve.MAX_TARGET + 1)).isInstanceOf(IllegalArgumentException.class);
    }
}
