package com.devscafe.citymustgrow.core.trade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.LongRange;
import org.junit.jupiter.api.Test;

class PriceCurveTest {

    private final PriceCurve iron = new PriceCurve(0.25, 400);

    @Test
    void costs_twice_the_base_price_with_no_stock_and_the_base_price_at_the_target() {
        assertThat(iron.unitPrice(0)).isEqualTo(0.5);
        assertThat(iron.unitPrice(400)).isEqualTo(0.25);
        assertThat(iron.unitPrice(1_200)).isEqualTo(0.125);
    }

    @Test
    void a_lot_is_worth_the_integral_of_the_unit_price_over_the_stock_it_moves() {
        // 2 * 0.25 * 400 * ln(2) emeralds for the first 400 units
        assertThat(iron.valueMicros(0, 400)).isEqualTo(Math.round(1_000_000 * 200 * Math.log(2)));
        assertThat(iron.valueMicros(400, 0)).isEqualTo(iron.valueMicros(0, 400));
    }

    @Test
    void the_more_stock_the_less_the_same_lot_is_worth() {
        assertThat(iron.valueMicros(0, 64)).isGreaterThan(iron.valueMicros(400, 464));
        assertThat(iron.valueMicros(400, 464)).isGreaterThan(iron.valueMicros(4_000, 4_064));
    }

    @Test
    void rejects_meaningless_curves() {
        assertThatThrownBy(() -> new PriceCurve(0, 10)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PriceCurve(Double.NaN, 10)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PriceCurve(1, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PriceCurve(PriceCurve.MAX_BASE_PRICE + 1, 10)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PriceCurve(1, PriceCurve.MAX_TARGET + 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> iron.cumulativeMicros(-1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Property
    void lot_values_add_up_exactly_however_the_stock_range_is_split(@ForAll @LongRange(max = 100_000) long a,
                                                                       @ForAll @LongRange(max = 100_000) long b,
                                                                       @ForAll @LongRange(max = 100_000) long c) {
        long low = Math.min(a, Math.min(b, c));
        long high = Math.max(a, Math.max(b, c));
        long mid = a + b + c - low - high;

        assertThat(iron.valueMicros(low, mid) + iron.valueMicros(mid, high)).isEqualTo(iron.valueMicros(low, high));
    }

    @Property
    void cumulative_value_never_decreases(@ForAll @LongRange(max = 1_000_000) long stock) {
        assertThat(iron.cumulativeMicros(stock + 1)).isGreaterThanOrEqualTo(iron.cumulativeMicros(stock));
    }
}
