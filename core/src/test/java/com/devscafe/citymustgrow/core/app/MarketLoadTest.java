package com.devscafe.citymustgrow.core.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.port.InMemoryVillageRepository;
import com.devscafe.citymustgrow.core.port.ManualGameClock;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Load (R4.13): many traders at several villages, all at once in random order, every kind of deal
 * (selling, buying, taking from the chest with and without emeralds) and days passing. Nothing is
 * created or lost, no stock or treasury goes below zero, and it all runs in time: the market takes
 * no locks (the server calls it from its one thread), so it cannot deadlock either.
 */
class MarketLoadTest {

    private static final ResourceId EMERALD = Market.CURRENCY;
    private static final List<ResourceId> GOODS = List.of(ResourceId.parse("bread"), ResourceId.parse("iron_ingot"),
            ResourceId.parse("oak_log"), ResourceId.parse("cobblestone"));
    private static final int VILLAGES = 5;
    private static final int TRADERS = 40;
    private static final int ORDERS = 50_000;

    /** What one trader carries. */
    private record Trader(TraderId id, Map<ResourceId, Long> bag) {

        long has(ResourceId item) {
            return bag.getOrDefault(item, 0L);
        }

        void add(ResourceId item, long amount) {
            bag.merge(item, amount, Long::sum);
        }
    }

    private final InMemoryVillageRepository villages = new InMemoryVillageRepository();
    private final ManualGameClock clock = new ManualGameClock();
    private final Market market = new Market(new PriceList(List.of(
            new TradeGood(GOODS.get(0), 0.2, 64, 2), new TradeGood(GOODS.get(1), 1.5, 32, 1),
            new TradeGood(GOODS.get(2), 0.25, 128, 2), new TradeGood(GOODS.get(3), 0.05, 256, 4))), MarketTerms.DEFAULT);
    private final MarketService service = new MarketService(villages, new InMemoryTradeLedger(), clock, () -> market,
            village -> true);

    @Test
    @Timeout(value = 20, unit = TimeUnit.SECONDS)
    void many_traders_at_many_villages_never_create_or_lose_anything() {
        var random = SimRandom.seeded(13);
        var towns = new ArrayList<Village>();
        for (int i = 0; i < VILLAGES; i++) {
            var village = Village.found(new VillageId(new UUID(7, i)), VillageSite.at(new Position(i * 500, 64, 0),
                    Landscape.PLAINS), "Feira " + i, i, 0L);
            village.growPopulation(5 + i * 3);
            village.stockpile().deposit(EMERALD, 300);
            GOODS.forEach(good -> village.stockpile().deposit(good, 200));
            villages.save(village);
            towns.add(village);
        }
        var traders = new ArrayList<Trader>();
        for (int i = 0; i < TRADERS; i++) {
            var trader = new Trader(new TraderId(new UUID(9, i)), new TreeMap<>());
            trader.add(EMERALD, 100);
            GOODS.forEach(good -> trader.add(good, 64));
            traders.add(trader);
        }
        var before = totals(towns, traders);
        int done = 0;

        for (int order = 0; order < ORDERS; order++) {
            var trader = traders.get(random.nextInt(TRADERS));
            var village = towns.get(random.nextInt(VILLAGES));
            var item = GOODS.get(random.nextInt(GOODS.size()));
            long amount = 1 + random.nextInt(128);
            switch (random.nextInt(10)) {
                case 0, 1, 2, 3 -> {
                    var deal = service.sell(village, trader.id(), item, Math.min(amount, trader.has(item)));
                    if (deal.done()) {
                        trader.add(item, -deal.quantity());
                        trader.add(EMERALD, deal.emeralds());
                        done++;
                    }
                }
                case 4, 5, 6, 7 -> {
                    var deal = service.buy(village, trader.id(), item, amount, trader.has(EMERALD));
                    if (deal.done()) {
                        trader.add(item, deal.quantity());
                        trader.add(EMERALD, -deal.emeralds());
                        done++;
                    }
                }
                case 8 -> {
                    // Out of the chest: the stock loses the goods, the trader pays what it can.
                    long took = village.stockpile().withdrawUpTo(item, Math.min(amount, 16));
                    trader.add(item, took);
                    if (took > 0) {
                        var taken = service.taken(village, trader.id(), Map.of(item, took), trader.has(EMERALD));
                        trader.add(EMERALD, -taken.paid());
                    }
                }
                default -> clock.advance(6_000);
            }
            for (var town : towns) {
                town.stockpile().snapshot().values().forEach(left -> assertThat(left).isNotNegative());
            }
            traders.forEach(each -> each.bag().values().forEach(left -> assertThat(left).isNotNegative()));
        }

        assertThat(totals(towns, traders)).isEqualTo(before);
        assertThat(done).isGreaterThan(ORDERS / 10);
    }

    /** Every good and every emerald, wherever it is. */
    private static Map<ResourceId, Long> totals(List<Village> towns, List<Trader> traders) {
        var totals = new TreeMap<ResourceId, Long>();
        towns.forEach(town -> town.stockpile().snapshot().forEach((item, amount) -> totals.merge(item, amount, Long::sum)));
        traders.forEach(trader -> trader.bag().forEach((item, amount) -> totals.merge(item, amount, Long::sum)));
        return totals;
    }
}
