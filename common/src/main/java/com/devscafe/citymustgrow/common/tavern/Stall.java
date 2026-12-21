package com.devscafe.citymustgrow.common.tavern;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.profession.OwnTrades;
import com.devscafe.citymustgrow.protocol.TradeMenu;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

/**
 * The wares of someone in a tavern who sells but is no villager («taberna viva»): the keeper's
 * drink, food and rooms, a bookseller's books, a travelling merchant's goods from afar. Their offers
 * are a trade's own file ({@code citymustgrow/offers/<wares>.json}, level 1 only), fresh every day;
 * they open in the kit's trade screen ({@link TradeMenu}) as a villager's trades do. They teach no
 * trade and never level up.
 */
public final class Stall implements Merchant {

    /** More wares a stall takes from another system each day (a bookseller's skill books), by its offers file. */
    @FunctionalInterface
    public interface Wares {
        List<MerchantOffer> on(ServerLevel level, long day);
    }

    private static final Map<ResourceId, Wares> MORE = new ConcurrentHashMap<>();

    /** Set once by the composition root: {@code more} joins the offers of every stall selling from {@code wares}. */
    public static void alsoSells(ResourceId wares, Wares more) {
        MORE.put(wares, more);
    }

    private final Entity seller;
    private final ResourceId wares;
    private MerchantOffers offers;
    private long stockedDay = Long.MIN_VALUE;
    private Player trading;

    public Stall(Entity seller, ResourceId wares) {
        this.seller = seller;
        this.wares = wares;
    }

    /** The offers file they sell from. */
    public ResourceId wares() {
        return wares;
    }

    /** What they sell today (made fresh on a new day). */
    public MerchantOffers offersOn(long day) {
        if (offers == null || day != stockedDay) {
            stockedDay = day;
            offers = new MerchantOffers();
            for (var offer : OwnTrades.of(wares, OwnTrades.FIRST_LEVEL).orElse(List.of())) {
                offer.make().ifPresent(offers::add);
            }
            if (seller.level() instanceof ServerLevel level) {
                MORE.getOrDefault(wares, (where, when) -> List.of()).on(level, day).forEach(offers::add);
            }
        }
        return offers;
    }

    /** Opens their wares to {@code player} in the kit's trade screen; whether it opened. */
    public boolean open(ServerPlayer player, long day, Component title) {
        if (trading != null && trading != player && trading.isAlive()) {
            return false;
        }
        var today = offersOn(day);
        if (today.isEmpty()) {
            return false;
        }
        trading = player;
        var opened = player.openMenu(new SimpleMenuProvider((id, inventory, who) -> new TradeMenu(id, inventory, this), title));
        if (opened.isEmpty()) {
            trading = null;
            return false;
        }
        player.sendMerchantOffers(opened.getAsInt(), today, 1, 0, false, false);
        return true;
    }

    @Override
    public void setTradingPlayer(Player player) {
        trading = player;
    }

    @Override
    public Player getTradingPlayer() {
        return trading;
    }

    @Override
    public MerchantOffers getOffers() {
        return offers == null ? new MerchantOffers() : offers;
    }

    @Override
    public void overrideOffers(MerchantOffers offers) {
        this.offers = offers;
    }

    @Override
    public void notifyTrade(MerchantOffer offer) {
        offer.increaseUses();
    }

    @Override
    public void notifyTradeUpdated(ItemStack stack) {
    }

    @Override
    public int getVillagerXp() {
        return 0;
    }

    @Override
    public void overrideXp(int xp) {
    }

    @Override
    public boolean showProgressBar() {
        return false;
    }

    @Override
    public SoundEvent getNotifyTradeSound() {
        return SoundEvents.VILLAGER_YES;
    }

    @Override
    public boolean isClientSide() {
        return seller.level().isClientSide();
    }

    @Override
    public boolean stillValid(Player player) {
        return trading == player && seller.isAlive() && seller.distanceToSqr(player) <= 64;
    }
}
