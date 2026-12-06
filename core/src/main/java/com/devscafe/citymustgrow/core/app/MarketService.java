package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.port.GameClock;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.trade.Deal.Status;
import com.devscafe.citymustgrow.core.trade.Deal;
import com.devscafe.citymustgrow.core.trade.Market;
import com.devscafe.citymustgrow.core.trade.PriceCurve;
import com.devscafe.citymustgrow.core.trade.Quote;
import com.devscafe.citymustgrow.core.trade.MarketInterest;
import com.devscafe.citymustgrow.core.trade.Standing;
import com.devscafe.citymustgrow.core.trade.TradeGood;
import com.devscafe.citymustgrow.core.trade.TradeLedger;
import com.devscafe.citymustgrow.core.trade.TradeRecord.Side;
import com.devscafe.citymustgrow.core.trade.TradeRecord;
import com.devscafe.citymustgrow.core.trade.TraderId;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.BiFunction;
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
 *
 * <p>Every trade earns standing: a base for the units traded plus the emeralds. Selling the
 * village goods it cares for earns more, by tier ({@link MarketInterest}): its works' materials
 * twice as much, food up to three times as much when it runs short, rare goods up to three times.
 *
 * <p>Goods taken from the warehouse chest without paying are theft ({@link #theft}): the taker
 * loses {@link #THEFT_PENALTY} times their worth in standing, and while their standing is below
 * zero the village does not buy from them, so stolen goods cannot be sold back to it. Buying from
 * the village earns the trust back.
 */
public final class MarketService {

    /** Standing lost per emerald of stolen goods. */
    public static final long THEFT_PENALTY = 3;
    /** Standing a blow to one of the village's villagers or golems costs (R4.9). */
    public static final long HURT_PENALTY = 10;
    /** Standing killing one of them costs (R4.9). */
    public static final long KILL_PENALTY = 100;

    /**
     * Goods taken from the warehouse chest (R4.10): those paid for out of the trader's emeralds, the
     * emeralds that cost, and what the rest, stolen, was worth.
     */
    public record Taken(Map<ResourceId, Long> paidFor, long paid, long stolenWorth) {

        public static final Taken NOTHING = new Taken(Map.of(), 0, 0);
    }

    private final VillageRepository villages;
    private final TradeLedger ledger;
    private final GameClock clock;
    private final Supplier<Market> market;
    private final Predicate<Village> settleWarehouse;
    private final BiFunction<Village, ResourceId, Long> demand;
    private final BiFunction<Village, TraderId, Long> alliedPoints;
    private BiFunction<Village, ResourceId, MarketInterest> interest = (village, item) -> MarketInterest.NONE;

    /**
     * @param market          asked on every call, so reloaded prices take effect at once
     * @param settleWarehouse syncs the village's warehouse chest now; false if it cannot
     */
    public MarketService(VillageRepository villages, TradeLedger ledger, GameClock clock, Supplier<Market> market,
                         Predicate<Village> settleWarehouse) {
        this(villages, ledger, clock, market, settleWarehouse, (village, item) -> 0L);
    }

    /** @param demand units the village wants of a good beyond its target ({@link MarketDemand}) */
    public MarketService(VillageRepository villages, TradeLedger ledger, GameClock clock, Supplier<Market> market,
                         Predicate<Village> settleWarehouse, BiFunction<Village, ResourceId, Long> demand) {
        this(villages, ledger, clock, market, settleWarehouse, demand, (village, trader) -> 0L);
    }

    /**
     * @param alliedPoints standing points the trader brings from the village's allies (Phase 5
     *                     relations): a good name, or a thief's, travels between friends
     */
    public MarketService(VillageRepository villages, TradeLedger ledger, GameClock clock, Supplier<Market> market,
                         Predicate<Village> settleWarehouse, BiFunction<Village, ResourceId, Long> demand,
                         BiFunction<Village, TraderId, Long> alliedPoints) {
        this.villages = Objects.requireNonNull(villages, "villages");
        this.ledger = Objects.requireNonNull(ledger, "ledger");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.market = Objects.requireNonNull(market, "market");
        this.settleWarehouse = Objects.requireNonNull(settleWarehouse, "settleWarehouse");
        this.demand = Objects.requireNonNull(demand, "demand");
        this.alliedPoints = Objects.requireNonNull(alliedPoints, "alliedPoints");
    }

    /**
     * How the village cares for each good ({@link MarketInterest}): its tier on the market screen and
     * the standing selling it earns. Without it every good earns the usual standing.
     */
    public MarketService withInterest(BiFunction<Village, ResourceId, MarketInterest> interest) {
        this.interest = Objects.requireNonNull(interest, "interest");
        return this;
    }

    public MarketInterest interest(Village village, ResourceId item) {
        return interest.apply(village, item);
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

    /**
     * Units of the good the village still asks for: what it lacks to reach its usual target plus
     * what it wants on top (its next building, food for the coming days); 0 if it wants none on top.
     */
    public long wanted(Village village, ResourceId item) {
        long extra = demand(village, item);
        var good = market.get().prices().find(item);
        if (extra <= 0 || good.isEmpty()) {
            return 0;
        }
        return Math.max(0, good.get().curve(village.population(), extra).target() - village.stockpile().amount(item));
    }

    /** Units of a good the village wants beyond its usual target (its next building, food for the coming days). */
    public long demand(Village village, ResourceId item) {
        return Math.max(0, demand.apply(village, item));
    }

    /** The trader's price bonus with this village today. */
    public int bonusBasisPoints(Village village, TraderId trader) {
        var current = market.get();
        return ledger.standing(village.id(), trader).bonusBasisPoints(current.terms(), today(),
                alliedPoints.apply(village, trader));
    }

    /**
     * The trader took these goods from the warehouse chest without paying (the stock already lost
     * them): they lose standing worth {@link #THEFT_PENALTY}× what the village would have paid for
     * the goods, and it is remembered in the history. Returns that worth, in emeralds.
     */
    public long theft(Village village, TraderId trader, Map<ResourceId, Long> goods) {
        var current = market.get();
        long worth = 0;
        for (var entry : new TreeMap<>(goods).entrySet()) {
            var good = current.prices().find(entry.getKey());
            if (good.isEmpty() || entry.getValue() <= 0) {
                continue;
            }
            var curve = good.get().curve(village.population(), demand.apply(village, entry.getKey()));
            long value = current.saleValue(curve, village.stockpile().amount(entry.getKey()), entry.getValue(), 0);
            worth += value;
            var standing = ledger.standing(village.id(), trader).penalize(THEFT_PENALTY * value, today());
            ledger.record(village.id(), new TradeRecord(clock.gameTime(), trader, Side.STOLE, entry.getKey(),
                    entry.getValue(), value), standing);
        }
        return worth;
    }

    /**
     * The trader took these goods from the warehouse chest (the stock already lost them) carrying
     * {@code budget} emeralds (R4.10): as many as the budget covers are bought, at the price of buying
     * them over the counter, good by good; the rest is {@link #theft}. The caller takes
     * {@link Taken#paid()} emeralds from the trader.
     */
    public Taken taken(Village village, TraderId trader, Map<ResourceId, Long> goods, long budget) {
        var current = market.get();
        long today = today();
        long left = Math.max(0, budget);
        var paidFor = new TreeMap<ResourceId, Long>();
        var stolen = new TreeMap<ResourceId, Long>();
        long paid = 0;
        for (var entry : new TreeMap<>(goods).entrySet()) {
            var good = current.prices().find(entry.getKey());
            long units = entry.getValue();
            if (good.isEmpty() || units <= 0) {
                continue;
            }
            var curve = good.get().curve(village.population(), demand.apply(village, entry.getKey()));
            var standing = ledger.standing(village.id(), trader);
            int bonus = standing.bonusBasisPoints(current.terms(), today, alliedPoints.apply(village, trader));
            long before = village.stockpile().amount(entry.getKey()) + units;
            long bought = current.affordable(curve, before, units, left, bonus);
            if (bought > 0) {
                long cost = current.purchaseCost(curve, before, bought, bonus);
                left -= cost;
                paid += cost;
                paidFor.put(entry.getKey(), bought);
                village.stockpile().deposit(Market.CURRENCY, cost);
                ledger.record(village.id(), new TradeRecord(clock.gameTime(), trader, Side.BOUGHT, entry.getKey(), bought, cost),
                        standing.earn(MarketInterest.NONE.standingFor(bought, cost), today));
            }
            if (units > bought) {
                stolen.put(entry.getKey(), units - bought);
            }
        }
        if (paid > 0) {
            villages.save(village);
        }
        long worth = stolen.isEmpty() ? 0 : theft(village, trader, stolen);
        return paidFor.isEmpty() && worth == 0 ? Taken.NOTHING : new Taken(Map.copyOf(paidFor), paid, worth);
    }

    /**
     * The trader hurt ({@code killed} false) or killed one of the village's villagers or golems
     * ({@code victim}: its kind): it costs {@link #HURT_PENALTY} or {@link #KILL_PENALTY} of standing,
     * at once, and is remembered in the history (R4.9). Returns the standing lost.
     */
    public long harm(Village village, TraderId trader, ResourceId victim, boolean killed) {
        long penalty = killed ? KILL_PENALTY : HURT_PENALTY;
        var standing = ledger.standing(village.id(), trader).penalize(penalty, today());
        ledger.record(village.id(), new TradeRecord(clock.gameTime(), trader, Side.HARMED, victim, killed ? 0 : 1, penalty),
                standing);
        return penalty;
    }

    /** The trader offers up to {@code offered} units; the village takes as many as it can pay for. */
    public Deal sell(Village village, TraderId trader, ResourceId item, long offered) {
        return trade(village, trader, item, offered, terms -> {
            if (terms.standing().untrusted(terms.today())) {
                return Deal.refused(Status.UNTRUSTED, item);
            }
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
        // Settling may have just found a theft by this very trader: decide on the standing after it.
        terms = terms(village, trader, item);
        // Decided before the sale: the sale itself may cover what the village asked for.
        var care = side == Side.SOLD ? interest(village, item) : MarketInterest.NONE;
        var deal = exchange.apply(terms.get());
        if (deal.done()) {
            long earned = care.standingFor(deal.quantity(), deal.emeralds());
            ledger.record(village.id(), new TradeRecord(clock.gameTime(), trader, side, item, deal.quantity(), deal.emeralds()),
                    terms.get().standing().earn(earned, terms.get().today()));
            villages.save(village);
            settleWarehouse.test(village);
        }
        return deal;
    }

    private Optional<Terms> terms(Village village, TraderId trader, ResourceId item) {
        var current = market.get();
        long today = today();
        var standing = ledger.standing(village.id(), trader);
        return current.prices().find(item).map(good -> new Terms(current, good,
                good.curve(village.population(), demand.apply(village, item)), today,
                standing, standing.bonusBasisPoints(current.terms(), today, alliedPoints.apply(village, trader))));
    }

    private long today() {
        return GameTime.day(clock.gameTime());
    }

    private static long treasury(Village village) {
        return village.stockpile().amount(Market.CURRENCY);
    }
}
