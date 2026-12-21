package com.devscafe.citymustgrow.common.commerce;

import com.devscafe.citymustgrow.common.sheet.Sheets;
import com.devscafe.citymustgrow.core.progression.Practice;
import com.devscafe.citymustgrow.protocol.TradeMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

/**
 * A seller's wares laid out for one buyer, in the kit's trade screen (decision comercios): made
 * fresh each time the buyer comes, they teach no trade and never level up; every emerald that
 * changes hands teaches the buyer Trade, as the market's do. What is on it is the subclass's.
 */
abstract class OpenStall implements Merchant {

    private final Entity seller;
    protected final ServerPlayer buyer;
    protected final MerchantOffers offers = new MerchantOffers();
    private Player trading;

    OpenStall(Entity seller, ServerPlayer buyer) {
        this.seller = seller;
        this.buyer = buyer;
    }

    /** What the buyer is shown. */
    public MerchantOffers offers() {
        return offers;
    }

    /** Opens the stall to its buyer; whether it opened (nothing on it: no). */
    boolean open(Component title) {
        if (offers.isEmpty()) {
            return false;
        }
        trading = buyer;
        var opened = buyer.openMenu(new SimpleMenuProvider((id, inventory, who) -> new TradeMenu(id, inventory, this), title));
        if (opened.isEmpty()) {
            trading = null;
            return false;
        }
        buyer.sendMerchantOffers(opened.getAsInt(), offers, 1, 0, false, false);
        return true;
    }

    /** One of the stall's offers was taken (after its uses went up and the emeralds taught Trade). */
    protected void taken(MerchantOffer offer) {
    }

    @Override
    public final void notifyTrade(MerchantOffer offer) {
        offer.increaseUses();
        Sheets.practise(buyer, Practice.TRADED_EMERALD, emeralds(offer.getCostA()) + emeralds(offer.getCostB()) + emeralds(offer.getResult()));
        taken(offer);
    }

    private static long emeralds(ItemStack stack) {
        return stack.is(Items.EMERALD) ? stack.getCount() : 0;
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
        return offers;
    }

    @Override
    public void overrideOffers(MerchantOffers replaced) {
        // The server's offers are the stall's; a client's copy is never taken back.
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
