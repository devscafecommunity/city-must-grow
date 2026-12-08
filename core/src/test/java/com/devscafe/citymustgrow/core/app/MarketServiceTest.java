package com.devscafe.citymustgrow.core.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.port.InMemoryVillageRepository;
import com.devscafe.citymustgrow.core.port.ManualGameClock;
import com.devscafe.citymustgrow.core.trade.Deal.Status;
import com.devscafe.citymustgrow.core.trade.Deal;
import com.devscafe.citymustgrow.core.trade.InMemoryTradeLedger;
import com.devscafe.citymustgrow.core.trade.Market;
import com.devscafe.citymustgrow.core.trade.MarketInterest;
import com.devscafe.citymustgrow.core.trade.MarketTerms;
import com.devscafe.citymustgrow.core.trade.PriceCurve;
import com.devscafe.citymustgrow.core.trade.PriceList;
import com.devscafe.citymustgrow.core.trade.TradeGood;
import com.devscafe.citymustgrow.core.trade.TradeRecord;
import com.devscafe.citymustgrow.core.trade.TraderId;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Storage;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MarketServiceTest {

    private static final ResourceId IRON = ResourceId.parse("iron_ingot");
    private static final ResourceId BREAD = ResourceId.parse("bread");
    private static final ResourceId EMERALD = Market.CURRENCY;
    private static final TraderId ALEX = new TraderId(new UUID(1, 1));

    private final InMemoryVillageRepository villages = new InMemoryVillageRepository();
    private final InMemoryTradeLedger ledger = new InMemoryTradeLedger();
    private final ManualGameClock clock = new ManualGameClock();
    private final Market market = new Market(new PriceList(List.of(
            new TradeGood(IRON, 0.25, 400, 0), new TradeGood(BREAD, 0.2, 64, 0))), MarketTerms.DEFAULT);
    private final MarketService service = new MarketService(villages, ledger, clock, () -> market);
    private final Village village = Village.found(new VillageId(new UUID(0, 9)),
            VillageSite.at(new Position(0, 64, 0), Landscape.PLAINS), "Feira", 1L, 0L);

    @Test
    void a_sale_moves_goods_into_the_stock_and_emeralds_out_of_the_treasury() {
        village.stockpile().deposit(EMERALD, 500);

        Deal deal = service.sell(village, ALEX, IRON, 640);

        assertThat(deal).isEqualTo(new Deal(Status.DONE, IRON, 640, 171));
        assertThat(village.stockpile().amount(IRON)).isEqualTo(640);
        assertThat(village.stockpile().amount(EMERALD)).isEqualTo(500 - 171);
        assertThat(villages.find(village.id())).isPresent();
        assertThat(ledger.history(village.id())).containsExactly(new TradeRecord(0, ALEX, TradeRecord.Side.SOLD, IRON, 640, 171));
    }

    @Test
    void a_purchase_moves_goods_out_of_the_stock_and_emeralds_into_the_treasury() {
        village.stockpile().deposit(IRON, 1_000);

        Deal deal = service.buy(village, ALEX, IRON, 64, 50);

        assertThat(deal.status()).isEqualTo(Status.DONE);
        assertThat(deal.quantity()).isEqualTo(64);
        assertThat(village.stockpile().amount(IRON)).isEqualTo(1_000 - 64);
        assertThat(village.stockpile().amount(EMERALD)).isEqualTo(deal.emeralds());
        assertThat(ledger.history(village.id())).extracting(TradeRecord::side).containsExactly(TradeRecord.Side.BOUGHT);
    }

    @Test
    void the_village_never_pays_more_than_its_treasury() {
        village.stockpile().deposit(EMERALD, 10);

        Deal deal = service.sell(village, ALEX, IRON, 640);

        assertThat(deal.quantity()).isBetween(1L, 639L);
        assertThat(deal.emeralds()).isLessThanOrEqualTo(10);
        assertThat(village.stockpile().amount(EMERALD)).isEqualTo(10 - deal.emeralds());
        assertThat(service.sell(village, ALEX, IRON, 640).status()).isIn(Status.DONE, Status.VILLAGE_CANNOT_PAY);
    }

    @Test
    void selling_what_the_village_asks_for_earns_double_standing() {
        var wanting = new MarketService(villages, ledger, clock, () -> market,
                (target, item) -> item.equals(IRON) ? 600L : 0L)
                .withInterest((target, item) -> item.equals(IRON)
                        ? MarketInterest.of(1_000, false, 0, 0, 0) : MarketInterest.NONE);
        village.stockpile().deposit(EMERALD, 5_000);
        village.stockpile().deposit(BREAD, 10);
        var other = new TraderId(new UUID(2, 2));

        assertThat(wanting.wanted(village, IRON)).isEqualTo(1_000);
        assertThat(wanting.wanted(village, BREAD)).isZero();
        var iron = wanting.sell(village, ALEX, IRON, 64);
        long afterIron = ledger.standing(village.id(), ALEX).pending();
        var bread = wanting.sell(village, other, BREAD, 64);

        assertThat(afterIron).isEqualTo(2 * (64 / 16 + iron.emeralds()));
        assertThat(ledger.standing(village.id(), other).pending()).isEqualTo(64 / 16 + bread.emeralds());
        assertThat(wanting.wanted(village, IRON)).isEqualTo(1_000 - 64);
    }

    @Test
    void a_cheap_sale_still_earns_some_standing() {
        village.stockpile().deposit(EMERALD, 5_000);
        village.stockpile().deposit(BREAD, 10);

        var deal = service.sell(village, ALEX, BREAD, 16);

        assertThat(deal.done()).isTrue();
        assertThat(ledger.standing(village.id(), ALEX).pending()).isEqualTo(1 + deal.emeralds());
    }

    @Test
    void refusals_change_nothing() {
        village.stockpile().deposit(BREAD, 10);

        assertThat(service.sell(village, ALEX, ResourceId.parse("dirt"), 64).status()).isEqualTo(Status.NOT_TRADED_HERE);
        assertThat(service.sell(village, ALEX, IRON, 0).status()).isEqualTo(Status.NOTHING_OFFERED);
        assertThat(service.sell(village, ALEX, IRON, 64).status()).isEqualTo(Status.VILLAGE_CANNOT_PAY);
        assertThat(service.buy(village, ALEX, BREAD, 5, 100).status()).isEqualTo(Status.OUT_OF_STOCK);
        assertThat(service.buy(village, ALEX, IRON, 5, 100).status()).isEqualTo(Status.OUT_OF_STOCK);
        village.stockpile().deposit(IRON, 500);
        assertThat(service.buy(village, ALEX, IRON, 5, 0).status()).isEqualTo(Status.CANNOT_AFFORD);

        assertThat(village.stockpile().amount(EMERALD)).isZero();
        assertThat(village.stockpile().amount(BREAD)).isEqualTo(10);
        assertThat(ledger.history(village.id())).isEmpty();
    }

    @Test
    void the_village_buys_only_what_its_stock_has_room_for() {
        village.stockpile().deposit(EMERALD, 100_000);
        village.stockpile().deposit(IRON, Storage.BASE - 10);

        Deal deal = service.sell(village, ALEX, IRON, 64);

        assertThat(deal.status()).isEqualTo(Status.DONE);
        assertThat(deal.quantity()).isEqualTo(10);
        assertThat(village.stockpile().amount(IRON)).isEqualTo(Storage.BASE);
        assertThat(service.sell(village, ALEX, IRON, 64).status()).isEqualTo(Status.WAREHOUSE_FULL);
        assertThat(village.stockpile().amount(IRON)).isEqualTo(Storage.BASE);
    }

    @Test
    void fair_trading_earns_a_better_price_from_the_next_day() {
        village.stockpile().deposit(EMERALD, 100_000);
        village.stockpile().deposit(IRON, 400);
        long before = service.quote(village, ALEX, IRON, 64).orElseThrow().sellValue();
        service.sell(village, ALEX, IRON, 64);
        village.stockpile().withdrawUpTo(IRON, 64);
        ledger.record(village.id(), new TradeRecord(0, ALEX, TradeRecord.Side.SOLD, IRON, 1, 0),
                ledger.standing(village.id(), ALEX).earn(20_000, 0));

        assertThat(service.quote(village, ALEX, IRON, 64).orElseThrow().sellValue()).isEqualTo(before);
        clock.advance(GameTime.TICKS_PER_DAY);
        assertThat(service.quote(village, ALEX, IRON, 64).orElseThrow().sellValue()).isGreaterThan(before);
        assertThat(service.quote(village, ALEX, IRON, 64).orElseThrow().bonusBasisPoints()).isEqualTo(MarketTerms.DEFAULT.maxBonusBasisPoints());
    }

    @Test
    void quotes_show_what_a_lot_would_fetch_now() {
        village.stockpile().deposit(IRON, 400);

        var quote = service.quote(village, ALEX, IRON, 64).orElseThrow();

        assertThat(quote.stock()).isEqualTo(400);
        assertThat(quote.unitPrice()).isEqualTo(0.25);
        assertThat(quote.sellValue()).isEqualTo(13);
        assertThat(quote.buyLot()).isEqualTo(64);
        assertThat(quote.buyCost()).isEqualTo(market.purchaseCost(new PriceCurve(0.25, 400), 400, 64, 0));
        village.stockpile().withdrawUpTo(IRON, 360); // 40 left, 100 is the reserve
        assertThat(service.quote(village, ALEX, IRON, 64).orElseThrow().buyLot()).isZero();
        assertThat(quote.treasury()).isZero();
    }

    @Test
    void taking_from_the_warehouse_without_paying_is_theft_and_the_village_stops_buying_from_the_thief() {
        village.stockpile().deposit(EMERALD, 500);

        long worth = service.theft(village, ALEX, Map.of(IRON, 64L));
        Deal resale = service.sell(village, ALEX, IRON, 64);

        assertThat(worth).isPositive();
        assertThat(ledger.history(village.id())).containsExactly(
                new TradeRecord(0, ALEX, TradeRecord.Side.STOLE, IRON, 64, worth));
        assertThat(ledger.standing(village.id(), ALEX).points()).isEqualTo(-MarketService.THEFT_PENALTY * worth);
        assertThat(resale.status()).isEqualTo(Status.UNTRUSTED);
        assertThat(village.stockpile().amount(IRON)).isZero();
    }

    @Test
    void buying_from_the_village_earns_the_thiefs_trust_back() {
        village.stockpile().deposit(EMERALD, 500);
        village.stockpile().deposit(BREAD, 10_000);
        long worth = service.theft(village, ALEX, Map.of(BREAD, 1L));
        long spend = MarketService.THEFT_PENALTY * worth + 10;

        var bought = service.buy(village, ALEX, BREAD, 10_000, spend);
        clock.advance(24_000);

        assertThat(bought.emeralds()).isGreaterThan(MarketService.THEFT_PENALTY * worth);
        assertThat(service.sell(village, ALEX, IRON, 8).status()).isEqualTo(Status.DONE);
    }

    @Test
    void goods_the_village_does_not_trade_are_not_counted() {
        assertThat(service.theft(village, ALEX, Map.of(ResourceId.parse("dirt"), 64L))).isZero();
        assertThat(ledger.history(village.id())).isEmpty();
    }

    @Test
    void two_traders_interleaving_orders_never_make_stock_or_treasury_negative() {
        var other = new TraderId(new UUID(2, 2));
        village.stockpile().deposit(EMERALD, 300);
        village.stockpile().deposit(IRON, 500);
        var random = new java.util.Random(7);
        for (int round = 0; round < 400; round++) {
            var trader = random.nextBoolean() ? ALEX : other;
            long quantity = 1 + random.nextInt(200);
            if (random.nextBoolean()) {
                service.sell(village, trader, IRON, quantity);
            } else {
                service.buy(village, trader, IRON, quantity, random.nextInt(100));
            }
            assertThat(village.stockpile().amount(IRON)).isGreaterThanOrEqualTo(0);
            assertThat(village.stockpile().amount(EMERALD)).isGreaterThanOrEqualTo(0);
        }
    }

    @Test
    void emeralds_and_goods_are_conserved_across_every_deal() {
        village.stockpile().deposit(EMERALD, 1_000);
        village.stockpile().deposit(IRON, 800);
        long emeraldsOfTraders = 0;
        long goodsOfTraders = 0;
        var random = new java.util.Random(11);
        for (int round = 0; round < 300; round++) {
            Deal deal = random.nextBoolean()
                    ? service.sell(village, ALEX, IRON, 1 + random.nextInt(150))
                    : service.buy(village, ALEX, IRON, 1 + random.nextInt(150), 1 + random.nextInt(60));
            if (deal.done() && deal.item().equals(IRON)) {
                boolean sold = ledger.history(village.id()).getLast().side() == TradeRecord.Side.SOLD;
                emeraldsOfTraders += sold ? deal.emeralds() : -deal.emeralds();
                goodsOfTraders += sold ? -deal.quantity() : deal.quantity();
            }
        }
        assertThat(village.stockpile().amount(EMERALD) + emeraldsOfTraders).isEqualTo(1_000);
        assertThat(village.stockpile().amount(IRON) + goodsOfTraders).isEqualTo(800);
    }

    @Test
    void splitting_an_order_into_many_small_ones_never_beats_one_big_one() {
        village.stockpile().deposit(EMERALD, 100_000);
        var split = Village.found(new VillageId(new UUID(0, 10)),
                VillageSite.at(new Position(0, 64, 0), Landscape.PLAINS), "Feira", 1L, 0L);
        split.stockpile().deposit(EMERALD, 100_000);
        villages.save(split);

        long whole = service.sell(village, new TraderId(new UUID(3, 3)), IRON, 640).emeralds();
        long pieces = 0;
        for (int i = 0; i < 640; i++) {
            pieces += service.sell(split, new TraderId(new UUID(4, 4)), IRON, 1).emeralds();
        }

        assertThat(pieces).isLessThanOrEqualTo(whole);
    }

    @Test
    void buying_back_what_was_just_sold_never_makes_a_profit() {
        village.stockpile().deposit(EMERALD, 10_000);
        village.stockpile().deposit(IRON, 1_000);
        long paid = 0;
        long cost = 0;
        for (int i = 0; i < 100; i++) {
            paid += service.sell(village, ALEX, IRON, 3).emeralds();
            cost += service.buy(village, ALEX, IRON, 3, 1_000).emeralds();
        }

        assertThat(paid).isLessThanOrEqualTo(cost);
    }

    @Test
    void goods_taken_from_the_chest_by_a_trader_with_emeralds_are_bought_not_stolen() {
        village.stockpile().deposit(IRON, 400 - 64); // 64 already out of the chest

        var taken = service.taken(village, ALEX, Map.of(IRON, 64L), 1_000);

        long price = market.purchaseCost(new PriceCurve(0.25, 400), 400, 64, 0);
        assertThat(taken).isEqualTo(new MarketService.Taken(Map.of(IRON, 64L), price, 0));
        assertThat(village.stockpile().amount(EMERALD)).isEqualTo(price);
        assertThat(ledger.history(village.id())).extracting(TradeRecord::side).containsExactly(TradeRecord.Side.BOUGHT);
        assertThat(ledger.standing(village.id(), ALEX).untrusted(0)).isFalse();
    }

    @Test
    void emeralds_taken_out_of_the_treasury_are_theft_whatever_the_trader_carries() {
        village.stockpile().deposit(EMERALD, 500 - 40); // 40 already out of the chest

        var taken = service.taken(village, ALEX, Map.of(EMERALD, 40L), 1_000);

        assertThat(taken).isEqualTo(new MarketService.Taken(Map.of(), 0, 40));
        assertThat(village.stockpile().amount(EMERALD)).isEqualTo(500 - 40);
        assertThat(ledger.history(village.id())).extracting(TradeRecord::side).containsExactly(TradeRecord.Side.STOLE);
        assertThat(ledger.standing(village.id(), ALEX).untrusted(0)).isTrue();
    }

    @Test
    void what_the_emeralds_do_not_cover_is_theft() {
        village.stockpile().deposit(IRON, 400 - 64);
        long half = market.purchaseCost(new PriceCurve(0.25, 400), 400, 32, 0);

        var taken = service.taken(village, ALEX, Map.of(IRON, 64L), half);

        assertThat(taken.paidFor()).containsEntry(IRON, 32L);
        assertThat(taken.paid()).isEqualTo(half);
        assertThat(taken.stolenWorth()).isPositive();
        assertThat(ledger.history(village.id())).extracting(TradeRecord::side)
                .containsExactly(TradeRecord.Side.BOUGHT, TradeRecord.Side.STOLE);
        assertThat(ledger.standing(village.id(), ALEX).untrusted(0)).isTrue();
    }

    @Test
    void with_no_emeralds_everything_taken_is_theft() {
        village.stockpile().deposit(EMERALD, 50);

        var taken = service.taken(village, ALEX, Map.of(BREAD, 10L), 0);

        assertThat(taken.paid()).isZero();
        assertThat(taken.stolenWorth()).isPositive();
        assertThat(village.stockpile().amount(EMERALD)).isEqualTo(50);
    }

    @Test
    void hurting_and_killing_its_villagers_costs_standing_and_is_remembered() {
        var villager = ResourceId.parse("villager");

        service.harm(village, ALEX, villager, false);
        service.harm(village, ALEX, ResourceId.parse("iron_golem"), true);

        assertThat(ledger.standing(village.id(), ALEX).points())
                .isEqualTo(-(MarketService.HURT_PENALTY + MarketService.KILL_PENALTY));
        assertThat(ledger.history(village.id())).containsExactly(
                new TradeRecord(0, ALEX, TradeRecord.Side.HARMED, villager, 1, MarketService.HURT_PENALTY),
                new TradeRecord(0, ALEX, TradeRecord.Side.HARMED, ResourceId.parse("iron_golem"), 0, MarketService.KILL_PENALTY));
        assertThat(service.sell(village, ALEX, IRON, 1).status()).isEqualTo(Status.UNTRUSTED);
    }
}
