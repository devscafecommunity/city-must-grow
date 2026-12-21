package com.devscafe.citymustgrow.common.trade;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.trade.Deal;
import com.devscafe.citymustgrow.core.trade.Market;
import com.devscafe.citymustgrow.core.trade.Quote;
import com.devscafe.citymustgrow.core.trade.TradeGood;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.protocol.MarketOffer.Good;
import com.devscafe.citymustgrow.protocol.MarketOffer.Mood;
import com.devscafe.citymustgrow.protocol.MarketOffer.Notice;
import com.devscafe.citymustgrow.protocol.MarketOffer;
import com.devscafe.citymustgrow.protocol.MarketOrder;
import java.util.Comparator;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * One player at one village's market: what the market screen shows ({@link #offer}) and the
 * orders it sends ({@link #order}).
 *
 * <p>Anti-dupe by construction: the client only names a good, a side and a number of stacks. The
 * {@link com.devscafe.citymustgrow.core.app.MarketService} settles the deal against the village's
 * stock and treasury, and the player's inventory changes by exactly the deal's quantities. Nothing
 * is ever put in a slot the client could take from, and closing or disconnecting leaves nothing behind.
 */
final class MarketCounter {

    /** A price this far (a fraction) from a good's usual price is explained to the player. */
    private static final double MOOD_MARGIN = 0.15;

    private final ServerPlayer player;
    private final MarketSession session;
    private final ResourceId stall;
    private final Set<ResourceId> featured;
    private final MarketOffer.Anchor anchor;
    private final PlayerPurse purse;

    MarketCounter(ServerPlayer player, MarketSession session, ResourceId stall, Set<ResourceId> featured,
                  MarketOffer.Anchor anchor) {
        this.player = player;
        this.session = session;
        this.stall = stall;
        this.featured = Set.copyOf(featured);
        this.anchor = anchor;
        this.purse = new PlayerPurse(player);
    }

    /** The landscape of the village this market is (where its goods are from, decision comercios). */
    Optional<com.devscafe.citymustgrow.core.village.Landscape> landscape() {
        return session.village().map(village -> village.site().landscape());
    }

    /** Still trading: the village exists and the player stands within reach of the market. */
    boolean open() {
        return player.isAlive() && session.village().isPresent()
                && anchor.reaches(player.getX(), player.getY(), player.getZ());
    }

    /** Carries out an order (whatever the client claims, only what the deal allows moves) and says how it went. */
    Notice order(MarketOrder order) {
        var item = Goods.item(order.item());
        var village = session.village();
        if (item.isEmpty() || village.isEmpty() || item.get() == Items.EMERALD) {
            return refusal(Deal.Status.NOT_TRADED_HERE, order.item());
        }
        if (order.selling() ? order.stacks() < 0 : order.stacks() <= 0 || order.stacks() > MarketOrder.MAX_STACKS) {
            return refusal(Deal.Status.NOTHING_OFFERED, order.item());
        }
        long units = (long) Math.min(order.stacks(), MarketOrder.MAX_STACKS) * item.get().getDefaultMaxStackSize();
        var deal = order.selling() ? sell(village.get(), item.get(), units) : buy(village.get(), item.get(), units);
        if (!deal.done()) {
            return refusal(deal.status(), order.item());
        }
        return new Notice(order.selling() ? "citymustgrow.market.sold" : "citymustgrow.market.bought", order.item(),
                deal.quantity(), deal.emeralds());
    }

    /**
     * The market as it stands now, with the outcome of the last order: what the building it saves up
     * for lacks first (most wanted first), then food, then rare goods, then the stall's goods, then
     * the rest.
     */
    MarketOffer offer(Notice notice) {
        var village = session.village();
        if (village.isEmpty()) {
            return MarketOffer.CLOSED;
        }
        var service = session.service();
        var goods = service.market().prices().goods().stream()
                .filter(good -> Goods.item(good.item()).isPresent())
                .map(good -> good(village.get(), good))
                .flatMap(Optional::stream)
                .sorted(Comparator.comparingInt(MarketCounter::rank)
                        .thenComparingLong(good -> -good.wanted())
                        .thenComparing(good -> !good.featured()).thenComparing(Good::item))
                .toList();
        return new MarketOffer(true, village.get().name(), stall.equals(Markets.NO_STALL) ? "" : stall.toString(), anchor,
                village.get().stockpile().amount(Market.CURRENCY), service.bonusBasisPoints(village.get(), session.trader()),
                purse.count(Items.EMERALD), goods, notice);
    }

    /** A good as the player sees it: one stack to buy, and to sell one stack or what they carry if less. */
    private Optional<Good> good(Village village, TradeGood good) {
        var item = Goods.item(good.item()).orElseThrow();
        var service = session.service();
        long stack = item.getDefaultMaxStackSize();
        long held = purse.count(item);
        long sellLot = Math.clamp(held, 1, stack);
        var care = service.interest(village, good.item());
        var interest = MarketOffer.Interest.valueOf(care.tier().name());
        return service.quote(village, session.trader(), good.item(), stack)
                .flatMap(buying -> service.quote(village, session.trader(), good.item(), sellLot)
                        .map(selling -> new Good(good.item().toString(), buying.stock(), held,
                                Math.round(buying.unitPrice() * 1000), selling.lot(), selling.sellValue(), buying.buyLot(),
                                buying.buyCost(), mood(village, good, buying), featured.contains(good.item()),
                                service.wanted(village, good.item()), interest, care.standingPercent(),
                                Math.round(good.basePrice() * 1000),
                                good.curve(village.population(), service.demand(village, good.item())).target(),
                                good.curve(village.population()).target())));
    }

    /** Building needs first, then food, then rare goods, then the rest. */
    private static int rank(Good good) {
        return switch (good.interest()) {
            case BUILDING -> 0;
            case FOOD -> 1;
            case RARE -> 2;
            case NONE -> 3;
        };
    }

    /** Why the price is what it is: the village wants the good, has little or plenty of it, or neither. */
    private Mood mood(Village village, TradeGood good, Quote quote) {
        long demand = session.service().demand(village, good.item());
        var curve = good.curve(village.population(), demand);
        if (demand > 0 && quote.stock() < curve.target()) {
            return Mood.WANTED;
        }
        if (quote.unitPrice() > good.basePrice() * (1 + MOOD_MARGIN)) {
            return Mood.SCARCE;
        }
        return quote.unitPrice() < good.basePrice() * (1 - MOOD_MARGIN) ? Mood.PLENTY : Mood.USUAL;
    }

    private Deal sell(Village village, Item item, long units) {
        long held = purse.count(item);
        long offered = units == 0 ? held : Math.min(units, held);
        if (offered > 0 && !purse.canBePaidAfterSelling(item, offered)) {
            return Deal.refused(Deal.Status.INVENTORY_FULL, Goods.id(item));
        }
        var deal = session.service().sell(village, session.trader(), Goods.id(item), offered);
        if (deal.done()) {
            purse.take(item, deal.quantity());
            purse.give(Items.EMERALD, deal.emeralds());
        }
        return deal;
    }

    private Deal buy(Village village, Item item, long units) {
        long room = purse.room(item);
        if (room == 0) {
            return Deal.refused(Deal.Status.INVENTORY_FULL, Goods.id(item));
        }
        long wanted = Math.min(units, room);
        var deal = session.service().buy(village, session.trader(), Goods.id(item), wanted, purse.count(Items.EMERALD));
        if (deal.done()) {
            purse.take(Items.EMERALD, deal.emeralds());
            purse.give(item, deal.quantity());
        }
        return deal;
    }

    static Notice refusal(Deal.Status status, String item) {
        return new Notice("citymustgrow.market.refused." + status.name().toLowerCase(Locale.ROOT), item, 0, 0);
    }
}
