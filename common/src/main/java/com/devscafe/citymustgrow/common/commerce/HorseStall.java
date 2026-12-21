package com.devscafe.citymustgrow.common.commerce;

import com.devscafe.citymustgrow.common.profession.OwnProfession;
import com.devscafe.citymustgrow.common.profession.OwnTrades;
import com.devscafe.citymustgrow.common.sheet.Sheets;
import com.devscafe.citymustgrow.core.commerce.HorseDealing;
import com.devscafe.citymustgrow.core.commerce.HorseLot;
import com.devscafe.citymustgrow.core.progression.Effect;
import com.devscafe.citymustgrow.core.progression.Skill;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.IntConsumer;
import net.minecraft.core.component.DataComponentExactPredicate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;

/**
 * The horse dealer's wares for one buyer (decision comercios §2): today's horses as written deeds
 * (each one once a day, its numbers read on the deed before buying), the gear of the dealer's offers
 * file ({@code offers/horse_dealer.json}: saddles, horse armour, blank deeds, every level), and an
 * offer for every deed the buyer carries, at the dealer's buy-back price. The buyer's Riding and
 * trade perks shape what is shown and what it costs ({@link HorseDealing}).
 */
public final class HorseStall extends OpenStall {

    /** The most emeralds one side of an offer holds; a dearer horse asks a second stack. */
    private static final int STACK = 64;
    /** Blank deeds the dealer has for a buyer each time. */
    private static final int BLANK_DEEDS = 16;

    /** Which of today's horses an offer sells. */
    private final Map<MerchantOffer, Integer> lots = new IdentityHashMap<>();
    private final IntConsumer sold;

    /** @param sold told the index of each of today's horses bought, so nobody buys it again today */
    HorseStall(Entity dealer, ServerPlayer buyer, long seed, long day, Set<Integer> gone, IntConsumer sold) {
        super(dealer, buyer);
        this.sold = sold;
        var level = buyer.level();
        int riding = Sheets.of(level, buyer.getUUID()).level(Skill.RIDING);
        int perks = Sheets.modifier(level, buyer.getUUID(), Effect.PRICE);
        for (var lot : HorseDealing.today(seed, day, riding, perks)) {
            if (!gone.contains(lot.index())) {
                var offer = horse(lot);
                lots.put(offer, lot.index());
                offers.add(offer);
            }
        }
        // A blank deed for a sheet of paper: what a horse is signed over on.
        offers.add(new MerchantOffer(new ItemCost(Items.PAPER, 1), Optional.empty(), HorseDeeds.blank(), BLANK_DEEDS, 0, 0));
        for (int at = OwnTrades.FIRST_LEVEL; at <= OwnTrades.LAST_LEVEL; at++) {
            OwnTrades.of(OwnProfession.HORSE_DEALER.id(), at).ifPresent(list -> list.forEach(offer -> offer.make().ifPresent(offers::add)));
        }
        buyBacks(perks).values().forEach(offers::add);
    }

    private static MerchantOffer horse(HorseLot lot) {
        long price = lot.price();
        var first = new ItemCost(Items.EMERALD, (int) Math.min(price, STACK));
        var second = price > STACK ? Optional.of(new ItemCost(Items.EMERALD, (int) Math.min(price - STACK, STACK))) : Optional.<ItemCost>empty();
        return new MerchantOffer(first, second, HorseDeeds.written(new HorseDeeds.Deed(lot.grade(), lot.stats(), lot.coat())), 1, 0, 0);
    }

    /** An offer for each different deed the buyer carries: that very deed for the dealer's price. */
    private Map<CustomData, MerchantOffer> buyBacks(int perks) {
        var backs = new LinkedHashMap<CustomData, MerchantOffer>();
        var inventory = buyer.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            var stack = inventory.getItem(slot);
            var deed = HorseDeeds.read(stack);
            var data = stack.get(DataComponents.CUSTOM_DATA);
            if (deed.isEmpty() || data == null || backs.containsKey(data)) {
                continue;
            }
            long pay = Math.min(STACK, HorseDealing.buyBack(deed.get().grade(), deed.get().stats(), perks));
            if (pay > 0) {
                var wanted = new ItemCost(BuiltInRegistries.ITEM.wrapAsHolder(HorseDeedItem.get()), 1,
                        DataComponentExactPredicate.expect(DataComponents.CUSTOM_DATA, data));
                backs.put(data, new MerchantOffer(wanted, Optional.empty(), new ItemStack(Items.EMERALD, (int) pay), 1, 0, 0));
            }
        }
        return backs;
    }

    @Override
    protected void taken(MerchantOffer offer) {
        var lot = lots.get(offer);
        if (lot != null) {
            sold.accept(lot);
        }
    }
}
