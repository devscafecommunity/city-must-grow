package com.devscafe.citymustgrow.core.contract;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.app.MarketService;
import com.devscafe.citymustgrow.core.port.InMemoryVillageRepository;
import com.devscafe.citymustgrow.core.port.ManualGameClock;
import com.devscafe.citymustgrow.core.trade.Deal;
import com.devscafe.citymustgrow.core.trade.InMemoryTradeLedger;
import com.devscafe.citymustgrow.core.trade.Market;
import com.devscafe.citymustgrow.core.trade.MarketTerms;
import com.devscafe.citymustgrow.core.trade.PriceList;
import com.devscafe.citymustgrow.core.trade.TradeGood;
import com.devscafe.citymustgrow.core.trade.TraderId;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.List;
import java.util.UUID;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

class ContractExchangeTest {

    private static final ResourceId IRON = ResourceId.parse("iron_ingot");
    private static final ResourceId EMERALD = Market.CURRENCY;
    private static final TraderId OWNER = new TraderId(new UUID(1, 1));
    private static final long LOT = 8;

    private final Market market = new Market(new PriceList(List.of(new TradeGood(IRON, 0.25, 400, 0))), MarketTerms.DEFAULT);
    private final MarketService service = new MarketService(new InMemoryVillageRepository(), new InMemoryTradeLedger(),
            new ManualGameClock(), () -> market, village -> true);

    private static Village village(long iron, long emeralds) {
        var village = Village.found(new VillageId(new UUID(0, 9)), VillageSite.at(new Position(0, 64, 0), Landscape.PLAINS),
                "Feira", 1L, 0L);
        village.stockpile().deposit(IRON, iron);
        village.stockpile().deposit(EMERALD, emeralds);
        return village;
    }

    @Test
    void a_buy_contract_hands_over_exactly_what_it_pays_for_and_fits_the_output() {
        var village = village(1_000, 0);

        var deal = ContractExchange.trade(service, village, OWNER, ContractMode.BUY, IRON, 50, 5, LOT);

        assertThat(deal.done()).isTrue();
        assertThat(deal.quantity()).isBetween(1L, 5L);
        assertThat(deal.emeralds()).isLessThanOrEqualTo(50);
        assertThat(village.stockpile().amount(IRON)).isEqualTo(1_000 - deal.quantity());
        assertThat(village.stockpile().amount(EMERALD)).isEqualTo(deal.emeralds());
    }

    @Test
    void with_no_room_in_the_output_nothing_is_consumed() {
        var village = village(1_000, 500);

        var buy = ContractExchange.trade(service, village, OWNER, ContractMode.BUY, IRON, 50, 0, LOT);
        var sell = ContractExchange.trade(service, village, OWNER, ContractMode.SELL, IRON, 50, 0, LOT);

        assertThat(buy.done()).isFalse();
        assertThat(sell.done()).isFalse();
        assertThat(village.stockpile().amount(IRON)).isEqualTo(1_000);
        assertThat(village.stockpile().amount(EMERALD)).isEqualTo(500);
    }

    @Test
    void a_sell_contract_only_sells_what_its_payment_fits_in_the_output() {
        var village = village(0, 5_000);

        var deal = ContractExchange.trade(service, village, OWNER, ContractMode.SELL, IRON, 64, 3, LOT);

        assertThat(deal.done()).isTrue();
        assertThat(deal.emeralds()).isLessThanOrEqualTo(3);
        assertThat(deal.quantity()).isLessThanOrEqualTo(LOT);
    }

    @Test
    void emeralds_are_never_the_good_of_a_contract() {
        var village = village(10, 10);

        assertThat(ContractExchange.trade(service, village, OWNER, ContractMode.BUY, EMERALD, 5, 5, LOT).status())
                .isEqualTo(Deal.Status.NOT_TRADED_HERE);
    }

    @Property(tries = 200)
    void chained_contracts_never_make_a_profit_and_never_exceed_the_stock(
            @ForAll @IntRange(min = 0, max = 2_000) int ironStock, @ForAll @IntRange(min = 0, max = 2_000) int treasury,
            @ForAll @IntRange(min = 0, max = 500) int ownerEmeralds, @ForAll @IntRange(min = 1, max = 30) int rounds) {
        var village = village(ironStock, treasury);
        long emeralds = ownerEmeralds;
        long iron = 0;
        long totalIron = ironStock + iron;
        long totalEmeralds = treasury + emeralds;

        for (int round = 0; round < rounds; round++) {
            // Contract A buys iron with the owner's emeralds; its output feeds contract B, which sells it back.
            var bought = ContractExchange.trade(service, village, OWNER, ContractMode.BUY, IRON, emeralds, 64, LOT);
            emeralds -= bought.emeralds();
            iron += bought.quantity();
            var sold = ContractExchange.trade(service, village, OWNER, ContractMode.SELL, IRON, iron, 4_096, LOT);
            iron -= sold.quantity();
            emeralds += sold.emeralds();

            assertThat(village.stockpile().amount(IRON)).isGreaterThanOrEqualTo(0);
            assertThat(village.stockpile().amount(EMERALD)).isGreaterThanOrEqualTo(0);
            assertThat(village.stockpile().amount(IRON) + iron).as("iron is conserved").isEqualTo(totalIron);
            assertThat(village.stockpile().amount(EMERALD) + emeralds).as("emeralds are conserved").isEqualTo(totalEmeralds);
            assertThat(emeralds).as("no profit from the chain").isLessThanOrEqualTo(ownerEmeralds);
        }
    }
}
