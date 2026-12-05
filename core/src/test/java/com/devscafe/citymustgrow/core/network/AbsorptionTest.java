package com.devscafe.citymustgrow.core.network;

import static com.devscafe.citymustgrow.core.network.NetworkFixture.BREAD;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.SETTINGS;
import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.trade.Market;
import com.devscafe.citymustgrow.core.trade.MarketTerms;
import com.devscafe.citymustgrow.core.trade.PriceList;
import com.devscafe.citymustgrow.core.trade.TradeGood;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AbsorptionTest {

    private static final ResourceId IRON = ResourceId.parse("iron_ingot");
    private static final ResourceId EMERALD = Market.CURRENCY;
    private static final Market MARKET = new Market(new PriceList(List.of(new TradeGood(IRON, 2, 64, 0))), MarketTerms.DEFAULT);
    private static final Absorption ABSORB = new com.devscafe.citymustgrow.core.app.MarketAbsorption(MARKET);
    /** A table whose only prize is a lot of 40 iron, and that always wins (the chance is certain from day 1). */
    private static final Windfalls CERTAIN = new Windfalls(List.of(new Windfalls.Entry(IRON, 1, 40, 40)),
            1000, 0, 1, 0, 0, 0, 100, 100, 256);

    private final VillageNetwork network = new VillageNetwork();
    private final Village sender = NetworkFixture.village(1, 0, 4, Map.of(BREAD, 10L));
    private final Village buyer = NetworkFixture.village(2, 300, 4, Map.of(BREAD, 10L, EMERALD, 1000L));
    private final java.util.TreeMap<VillageId, Village> villages = NetworkFixture.byId(List.of(sender, buyer));

    @Test
    void a_village_buys_up_to_its_target_and_what_it_can_pay() {
        var rich = ABSORB.offer(buyer, IRON, 1000);
        assertThat(rich.units()).isEqualTo(64); // the target stock is the ceiling of its demand

        var poor = NetworkFixture.village(3, 0, 4, Map.of(EMERALD, 5L));
        var outcome = ABSORB.offer(poor, IRON, 1000);
        assertThat(outcome.units()).isBetween(1L, 63L);
        assertThat(outcome.emeralds()).isLessThanOrEqualTo(5);
    }

    @Test
    void a_village_buys_nothing_it_already_has_in_plenty_or_that_has_no_price() {
        buyer.stockpile().deposit(IRON, 64);
        assertThat(ABSORB.offer(buyer, IRON, 10)).isEqualTo(Absorption.Outcome.NOTHING);
        assertThat(ABSORB.offer(buyer, BREAD, 10)).isEqualTo(Absorption.Outcome.NOTHING);
        assertThat(ABSORB.priced(BREAD)).isFalse();
    }

    @Test
    void the_price_falls_as_the_stock_rises() {
        var first = ABSORB.offer(buyer, IRON, 8);
        buyer.stockpile().deposit(IRON, 40);
        var later = ABSORB.offer(buyer, IRON, 8);

        assertThat(later.emeralds()).isLessThan(first.emeralds());
    }

    private void arrive(NetworkDay day, long arrival) {
        network.dispatch(Caravan.of(sender.id(), buyer.id(), Map.of(BREAD, 1L), arrival - 1, arrival));
        day.deliver(network, villages, caravan -> true);
    }

    @Test
    void the_destination_buys_the_lot_and_the_rest_goes_back_to_the_sender() {
        buyer.stockpile().deposit(IRON, 40); // wants only 24 more
        long iron = sender.stockpile().amount(IRON) + buyer.stockpile().amount(IRON);

        arrive(new NetworkDay(NetworkFixture.needs(), SETTINGS, CERTAIN, ABSORB), 1);

        assertThat(buyer.stockpile().amount(IRON)).isEqualTo(64); // 24 bought, no more than it wants
        assertThat(sender.stockpile().amount(EMERALD)).isPositive(); // paid from the destination's treasury
        assertThat(buyer.stockpile().amount(EMERALD)).isLessThan(1000);
        // The 16 it did not buy came back; the return trip's own lot (the same table) is a second draw
        assertThat(sender.stockpile().amount(IRON)).isGreaterThanOrEqualTo(16);
        assertThat(sender.life().chronicle().entries()).extracting(e -> e.key()).contains(NetworkDay.WINDFALL_RETURNED);
        // What the buyer paid, the sender got (the return trip's lot is not paid for).
        long paid = 1000 - buyer.stockpile().amount(EMERALD);
        assertThat(sender.stockpile().amount(EMERALD)).isEqualTo(paid);
        assertThat(sender.stockpile().amount(IRON) + buyer.stockpile().amount(IRON)).isGreaterThan(iron);
    }

    @Test
    void without_a_market_the_lot_is_a_gift_to_the_destination() {
        arrive(new NetworkDay(NetworkFixture.needs(), SETTINGS, CERTAIN), 1);

        assertThat(buyer.stockpile().amount(IRON)).isEqualTo(40);
        assertThat(sender.stockpile().amount(EMERALD)).isZero();
    }

    @Test
    void lots_never_pass_the_stock_ceiling_however_many_trips() {
        var day = new NetworkDay(NetworkFixture.needs(), SETTINGS, CERTAIN, ABSORB);
        for (long d = 1; d <= 60; d++) {
            arrive(day, d);
            assertThat(sender.stockpile().amount(IRON)).isLessThanOrEqualTo(CERTAIN.stockCap());
            assertThat(buyer.stockpile().amount(IRON)).isLessThanOrEqualTo(CERTAIN.stockCap());
        }
    }
}
