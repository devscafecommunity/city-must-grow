package com.devscafe.citymustgrow.core.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Stockpile;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class FastGrowthTest {

    private static final ResourceId LOG = ResourceId.parse("oak_log");
    private static final ResourceId BRICKS = ResourceId.parse("bricks");
    private static final ResourceId TORCH = ResourceId.parse("torch");

    @Test
    void keeps_the_kit_at_the_floor_and_a_bill_at_its_amount_whichever_is_more() {
        var floors = FastGrowth.floors(List.of(LOG, TORCH), Map.of(LOG, 10L, BRICKS, 200L));

        assertThat(floors).containsExactlyInAnyOrderEntriesOf(Map.of(BRICKS, 200L, LOG, FastGrowth.FLOOR, TORCH, FastGrowth.FLOOR));
    }

    @Test
    void tops_up_only_what_is_missing_and_tells_what_it_added() {
        var stock = new Stockpile();
        stock.deposit(LOG, 50);
        stock.deposit(TORCH, 500);

        var added = FastGrowth.topUp(stock, FastGrowth.floors(List.of(LOG, TORCH), Map.of(BRICKS, 120L)));

        assertThat(added).containsExactlyInAnyOrderEntriesOf(Map.of(BRICKS, 120L, LOG, FastGrowth.FLOOR - 50));
        assertThat(stock.amount(LOG)).isEqualTo(FastGrowth.FLOOR);
        assertThat(stock.amount(TORCH)).isEqualTo(500);
        assertThat(stock.amount(BRICKS)).isEqualTo(120);
    }

    @Test
    void a_full_stock_gets_nothing() {
        var stock = new Stockpile();
        FastGrowth.WORKS_KIT.forEach(item -> stock.deposit(item, FastGrowth.FLOOR));

        assertThat(FastGrowth.topUp(stock, FastGrowth.floors(FastGrowth.WORKS_KIT, Map.of()))).isEmpty();
    }

    @Test
    void a_negative_bill_asks_for_nothing() {
        assertThat(FastGrowth.floors(List.of(), Map.of(LOG, -5L))).containsExactlyEntriesOf(Map.of(LOG, 0L));
        assertThat(FastGrowth.topUp(new Stockpile(), Map.of(LOG, 0L))).isEmpty();
    }
}
