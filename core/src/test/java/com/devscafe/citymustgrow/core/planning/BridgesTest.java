package com.devscafe.citymustgrow.core.planning;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Stockpile;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BridgesTest {

    private static final ResourceId PLANKS = ResourceId.parse("spruce_planks");
    private static final ResourceId LOG = ResourceId.parse("birch_log");

    @Test
    void a_deck_column_takes_a_plank_or_else_a_log() {
        var stock = new Stockpile();
        assertThat(Bridges.cost(stock)).isEmpty();

        stock.deposit(LOG, 1);
        assertThat(Bridges.cost(stock)).contains(Map.of(LOG, 1L));

        stock.deposit(PLANKS, 1);
        assertThat(Bridges.pay(stock)).isTrue();
        assertThat(stock.amount(PLANKS)).isZero();
        assertThat(stock.amount(LOG)).isEqualTo(1);
    }

    @Test
    void paying_with_nothing_takes_nothing() {
        assertThat(Bridges.pay(new Stockpile())).isFalse();
    }
}
