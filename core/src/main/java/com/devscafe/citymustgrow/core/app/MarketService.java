package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.port.GameClock;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.trade.Deal;
import com.devscafe.citymustgrow.core.trade.Deal.Status;
import com.devscafe.citymustgrow.core.trade.Market;
import com.devscafe.citymustgrow.core.trade.PriceCurve;
import com.devscafe.citymustgrow.core.trade.Quote;
import com.devscafe.citymustgrow.core.trade.Standing;
import com.devscafe.citymustgrow.core.trade.TradeGood;
import com.devscafe.citymustgrow.core.trade.TradeLedger;
import com.devscafe.citymustgrow.core.trade.TradeRecord;
import com.devscafe.citymustgrow.core.trade.TradeRecord.Side;
import com.devscafe.citymustgrow.core.trade.TraderId;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Use case: players trade goods for emeralds with a village, in lots of any size.
 *
 * <p>The village's stockpile is the market: what players sell joins it, what they buy leaves it,
 * and emeralds come from and go to its treasury (the emeralds in that same stockpile). The
 * warehouse chest is settled right before each trade, so goods taken from it count, and right
 * after, so it never shows goods that were just sold. While it cannot be settled there is no trade.
 * Only the stockpile changes here; moving items in and out of the player's inventory is the
 * caller's job, for exactly the quantities of the returned {@link Deal}.
 */
public final class MarketService {

    private final VillageRepository villages;
    private final TradeLedger ledger;
    private final GameClock clock;
    private final Supplier<Market> market;
    private final Predicate<Village> settleWarehouse;

    /**
     * @param market          asked on every call, so reloaded prices take effect at once
     * @param settleWarehouse syncs the village's warehouse chest now; false if it cannot
     */
    public MarketService(VillageRepository villages, TradeLedger ledger, GameClock clock, Supplier<Market> market,
                         Predicate<Village> settleWarehouse) {
        this.villages = Objects.requireNonNull(villages, "villages");
        this.ledger = Objects.requireNonNull(ledger, "ledger");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.market = Objects.requireNonNull(market, "market");
        this.settleWarehouse = Objects.requireNonNull(settleWarehouse, "settleWarehouse");
    }

    /** One trade request: the good, the market, and the trader's standing today. */
    private record Terms(Market market, TradeGood good, PriceCurve curve, long today, Standing standing, int bonus) {
    }

    public Market market() {
        return market.get();
    }

    /** What a lot of {@code lot} units would fetch and cost, if the village trades the item at all. */
    public Optional<Quote> quote(Village village, TraderId trader, ResourceId item, long lot) {
        return terms(village, trader, item).map(terms -> {
            long stock = village.stockpile().amount(item);
            long buyLot = Math.min(lot, Math.max(0, stock - terms.market().reserve(terms.curve())));
            return new Quote(item, lot, stock, terms.curve().unitPrice(stock),
                    terms.market().saleValue(terms.curve(), stock, lot, terms.bonus()),
                    buyLot, terms.market().purchaseCost(terms.curve(), stock, buyLot, terms.bonus()),
                    treasury(village), terms.bonus());
        });
    }

    /** The trader's price bonus with this village today. */
    public int bonusBasisPoints(Village village, TraderId trader) {
        var current = market.get();
        return ledger.standing(village.id(), trader).bonusBasisPoints(current.terms(), today());
    }

    /** The trader offers up to {@code offered} units; the village takes as many as it can pay for. */
    public Deal sell(Village village, TraderId trader, ResourceId item, long offered) {
        return trade(village, trader, item, offered, terms -> {
            long stock = village.stockpile().amount(item);
            long quantity = terms.market().sellable(terms.curve(), stock, offered, treasury(village), terms.bonus());
            long paid = terms.market().saleValue(terms.curve(), stock, quantity, terms.bonus());
            if (quantity == 0 || paid == 0) {
                return Deal.refused(Status.VILLAGE_CANNOT_PAY, item);
            }
            village.stockpile().deposit(item, quantity);
            village.stockpile().withdrawUpTo(Market.CURRENCY, paid);
            return new Deal(Status.DONE, item, quantity, paid);
        }, Side.SOLD);
    }

    /** The trader wants up to {@code wanted} units and has {@code budget} emeralds to pay with. */
    public Deal buy(Village village, TraderId trader, ResourceId item, long wanted, long budget) {
        return trade(village, trader, item, wanted, terms -> {
            long stock = village.stockpile().amount(item);
            long quantity = terms.market().buyable(terms.curve(), stock, wanted, budget, terms.bonus());
            if (quantity == 0) {
                boolean spare = stock > terms.market().reserve(terms.curve());
                return Deal.refused(spare ? Status.CANNOT_AFFORD : Status.OUT_OF_STOCK, item);
            }
            long cost = terms.market().purchaseCost(terms.curve(), stock, quantity, terms.bonus());
            village.stockpile().withdrawUpTo(item, quantity);
            village.stockpile().deposit(Market.CURRENCY, cost);
            return new Deal(Status.DONE, item, quantity, cost);
        }, Side.BOUGHT);
    }

    @FunctionalInterface
    private interface Exchange {
        Deal apply(Terms terms);
    }

    private Deal trade(Village village, TraderId trader, ResourceId item, long quantity, Exchange exchange,
                       Side side) {
        var terms = terms(village, trader, item);
        if (terms.isEmpty()) {
            return Deal.refused(Status.NOT_TRADED_HERE, item);
        }
        if (quantity <= 0) {
            return Deal.refused(Status.NOTHING_OFFERED, item);
        }
        if (!settleWarehouse.test(village)) {
            return Deal.refused(Status.WAREHOUSE_BUSY, item);
        }
        var deal = exchange.apply(terms.get());
        if (deal.done()) {
            ledger.record(village.id(), new TradeRecord(clock.gameTime(), trader, side, item, deal.quantity(), deal.emeralds()),
                    terms.get().standing().earn(deal.emeralds(), terms.get().today()));
            villages.save(village);
            settleWarehouse.test(village);
        }
        return deal;
    }

    private Optional<Terms> terms(Village village, TraderId trader, ResourceId item) {
        var current = market.get();
        long today = today();
        var standing = ledger.standing(village.id(), trader);
        return current.prices().find(item).map(good -> new Terms(current, good, good.curve(village.population()), today,
                standing, standing.bonusBasisPoints(current.terms(), today)));
    }

    private long today() {
        return GameTime.day(clock.gameTime());
    }

    private static long treasury(Village village) {
        return village.stockpile().amount(Market.CURRENCY);
    }
}
