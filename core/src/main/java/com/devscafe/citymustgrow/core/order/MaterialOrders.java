package com.devscafe.citymustgrow.core.order;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.economy.ItemGroups;
import com.devscafe.citymustgrow.core.economy.MaterialKey;
import com.devscafe.citymustgrow.core.economy.Payment;
import com.devscafe.citymustgrow.core.order.Account.Watch;
import com.devscafe.citymustgrow.core.trade.Market;
import com.devscafe.citymustgrow.core.trade.TradeGood;
import com.devscafe.citymustgrow.core.village.Stockpile;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.Comparator;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Predicate;

/**
 * The rule of material orders (decision village-progression §19): a village whose next building
 * lacks a material it cannot gather buys it with its emeralds from a travelling merchant.
 *
 * <p>Once a day the village looks at what its next building still lacks ({@code wanted}, counting
 * what caravans already bring). It <em>watches</em> each material for {@link OrderSettings#patienceDays}
 * days; then what it would not gather within {@link OrderSettings#reachDays} days, at the pace it was
 * seen gathering it, is ordered (so a village never buys what it gathers itself). Each good is priced
 * on the market's curve for the village with the merchant's markup, which rises with the units ordered
 * in the week ({@link Market#orderCost}); the village keeps a reserve of emeralds and stays within a
 * week's units and emeralds. A tag (any log) is bought as its cheapest priced member; a material with
 * no price is never ordered. The order is paid at once and arrives {@link OrderSettings#travelDays} later.
 */
public final class MaterialOrders {

    /** Chronicle key: the village ordered this many units from a merchant. */
    public static final String ORDERED = "materials_ordered";
    /** Chronicle key: a merchant's caravan brought this many units. */
    public static final String ARRIVED = "materials_arrived";

    private final Market market;
    private final ItemGroups groups;
    private final OrderSettings settings;

    public MaterialOrders(Market market, ItemGroups groups, OrderSettings settings) {
        this.market = Objects.requireNonNull(market, "market");
        this.groups = Objects.requireNonNull(groups, "groups");
        this.settings = Objects.requireNonNull(settings, "settings");
    }

    /**
     * The village's daily look at what it lacks ({@code wanted} is the cost of its next building,
     * {@code onTheWay} what caravans bring it): it watches, and may order. At most once a day.
     */
    public Optional<MaterialOrder> run(OrderBook book, Village village, Map<MaterialKey, Long> wanted,
                                       Map<ResourceId, Long> onTheWay, long day) {
        return weigh(book, village, wanted, onTheWay, day, false);
    }

    /** As {@link #run}, now, without waiting for its patience nor for tomorrow (an operator's order). */
    public Optional<MaterialOrder> force(OrderBook book, Village village, Map<MaterialKey, Long> wanted,
                                         Map<ResourceId, Long> onTheWay, long day) {
        return weigh(book, village, wanted, onTheWay, day, true);
    }

    /**
     * The orders accepted by {@code due} reach their village's stock (on {@code day}, for its chronicle);
     * an order for a village that is gone is lost. Returns how many were delivered.
     */
    public static int deliver(OrderBook book, Map<VillageId, Village> villages, long day, Predicate<MaterialOrder> due) {
        int delivered = 0;
        for (var order : book.arrivals(due)) {
            var village = villages.get(order.village());
            if (village != null) {
                order.goods().forEach(village.stockpile()::deposit);
                village.life().chronicle().record(day, ARRIVED, order.size());
                delivered++;
            }
        }
        return delivered;
    }

    private Optional<MaterialOrder> weigh(OrderBook book, Village village, Map<MaterialKey, Long> wanted,
                                          Map<ResourceId, Long> onTheWay, long day, boolean forced) {
        var account = book.account(village.id()).rolledTo(day);
        if (!settings.enabled() || (!forced && account.lastDay() >= day)) {
            return Optional.empty();
        }
        // What it lacks with what caravans bring (its pace is read on this), and what even its own orders leave.
        var lacking = Payment.missing(with(village.stockpile(), onTheWay), wanted, groups);
        var uncovered = Payment.missing(with(with(village.stockpile(), onTheWay), book.incoming(village.id())), wanted, groups);
        var watches = watch(account.watches(), lacking, day);
        account = account.watching(watches, day);
        var basket = new Basket(village, account);
        uncovered.forEach((key, units) -> basket.buy(key, beyondReach(watches.get(key), lacking.get(key), units, day, forced),
                units));
        book.keep(village.id(), basket.account());
        return basket.place(book, day);
    }

    /** Keeps watching what it still lacks (from when it first did), starts on what it newly lacks, drops the rest. */
    private static NavigableMap<MaterialKey, Watch> watch(Map<MaterialKey, Watch> before, Map<MaterialKey, Long> lacking,
                                                         long day) {
        var now = new TreeMap<MaterialKey, Watch>();
        lacking.forEach((key, units) -> now.put(key, before.getOrDefault(key, new Watch(day, units))));
        return now;
    }

    /**
     * Units of a material to order: none during the watch; then what is still uncovered less what the
     * village would gather within its reach at the pace it closed the gap since it began watching.
     */
    private long beyondReach(Watch watch, long lackingNow, long uncovered, long day, boolean forced) {
        long watched = day - watch.sinceDay();
        if (!forced && watched < settings.patienceDays()) {
            return 0;
        }
        long gained = Math.max(0, watch.missingThen() - lackingNow);
        long gathers = watched <= 0 ? 0 : gained * settings.reachDays() / watched;
        return Math.max(0, uncovered - gathers);
    }

    /** The good a material is bought as: the item itself, or a tag's cheapest priced member; none without a price. */
    private Optional<TradeGood> goodFor(MaterialKey key) {
        return switch (key) {
            case MaterialKey.Item item -> market.prices().find(item.id());
            case MaterialKey.Tag tag -> market.prices().goods().stream()
                    .filter(good -> groups.contains(tag.id(), good.item()))
                    .min(Comparator.comparingDouble(TradeGood::basePrice).thenComparing(TradeGood::item));
        };
    }

    /** One order being put together, within the village's reserve and the week's caps. */
    private final class Basket {

        private final Village village;
        private final Account account;
        private final TreeMap<ResourceId, Long> goods = new TreeMap<>();
        private long units;
        private long emeralds;

        Basket(Village village, Account account) {
            this.village = village;
            this.account = account;
        }

        /** Adds as many of {@code wanted} units of the material as the caps and the purse allow. */
        void buy(MaterialKey key, long wanted, long lacking) {
            var good = goodFor(key);
            if (wanted <= 0 || good.isEmpty()) {
                return;
            }
            var item = good.get().item();
            var curve = good.get().curve(village.population(), lacking);
            long stock = village.stockpile().amount(item);
            long before = account.weekUnits() + units;
            long room = Math.max(0, settings.weeklyUnits() - before);
            long purse = Math.max(0, Math.min(village.stockpile().amount(Market.CURRENCY) - settings.reserveEmeralds(),
                    settings.weeklyEmeralds() - account.weekEmeralds()) - emeralds);
            long bought = market.orderable(curve, stock, Math.min(wanted, room), purse, added -> settings.markup(before + added));
            if (bought > 0) {
                goods.merge(item, bought, Long::sum);
                units += bought;
                emeralds += market.orderCost(curve, stock, bought, settings.markup(before + bought));
            }
        }

        Account account() {
            return units == 0 ? account : account.ordered(units, emeralds);
        }

        /** Pays for what it holds and sends for it; nothing if it holds nothing. */
        Optional<MaterialOrder> place(OrderBook book, long day) {
            if (goods.isEmpty()) {
                return Optional.empty();
            }
            village.stockpile().withdrawUpTo(Market.CURRENCY, emeralds);
            var order = new MaterialOrder(village.id(), goods, emeralds, day, day + settings.travelDays());
            book.place(order);
            village.life().chronicle().record(day, ORDERED, units);
            return Optional.of(order);
        }
    }

    private static Stockpile with(Stockpile stock, Map<ResourceId, Long> extra) {
        var copy = new Stockpile();
        stock.snapshot().forEach(copy::deposit);
        extra.forEach(copy::deposit);
        return copy;
    }
}
