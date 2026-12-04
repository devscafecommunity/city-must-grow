package com.devscafe.citymustgrow.core.village;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devscafe.citymustgrow.api.ResourceId;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.LongRange;
import org.junit.jupiter.api.Test;

class StockpileTest {

    private static final ResourceId BREAD = ResourceId.parse("bread");
    private static final ResourceId LOG = ResourceId.parse("oak_log");

    @Test
    void unknown_resources_have_zero_stock() {
        assertThat(new Stockpile().amount(BREAD)).isZero();
    }

    @Test
    void deposits_accumulate() {
        var stock = new Stockpile();
        stock.deposit(BREAD, 5);
        stock.deposit(BREAD, 7);

        assertThat(stock.amount(BREAD)).isEqualTo(12);
    }

    @Test
    void withdraw_up_to_never_goes_negative_and_reports_what_was_taken() {
        var stock = new Stockpile();
        stock.deposit(BREAD, 3);

        assertThat(stock.withdrawUpTo(BREAD, 10)).isEqualTo(3);
        assertThat(stock.amount(BREAD)).isZero();
    }

    @Test
    void try_withdraw_is_all_or_nothing() {
        var stock = new Stockpile();
        stock.deposit(LOG, 4);

        assertThat(stock.tryWithdraw(LOG, 5)).isFalse();
        assertThat(stock.amount(LOG)).isEqualTo(4);
        assertThat(stock.tryWithdraw(LOG, 4)).isTrue();
        assertThat(stock.amount(LOG)).isZero();
    }

    @Test
    void negative_quantities_are_rejected() {
        var stock = new Stockpile();
        assertThatThrownBy(() -> stock.deposit(BREAD, -1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> stock.withdrawUpTo(BREAD, -1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void snapshot_is_sorted_and_omits_empty_entries() {
        var stock = new Stockpile();
        stock.deposit(LOG, 2);
        stock.deposit(BREAD, 1);
        stock.withdrawUpTo(LOG, 2);

        assertThat(stock.snapshot()).containsExactly(java.util.Map.entry(BREAD, 1L));
    }

    @Test
    void depositing_nothing_leaves_no_empty_entry() {
        var stock = new Stockpile();
        stock.deposit(LOG, 0);

        assertThat(stock.snapshot()).isEmpty();
    }

    @Property
    void stock_is_never_negative(@ForAll @LongRange(max = 1_000) long in, @ForAll @LongRange(max = 2_000) long out) {
        var stock = new Stockpile();
        stock.deposit(BREAD, in);
        stock.withdrawUpTo(BREAD, out);

        assertThat(stock.amount(BREAD)).isEqualTo(Math.max(0, in - out));
    }
}
