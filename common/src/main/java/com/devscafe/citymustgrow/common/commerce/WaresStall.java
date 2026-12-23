package com.devscafe.citymustgrow.common.commerce;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.apprentice.Apprentices;
import com.devscafe.citymustgrow.common.profession.OwnTrades;
import com.devscafe.citymustgrow.core.apprentice.Rank;
import com.devscafe.citymustgrow.core.apprentice.SmithsCraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/**
 * A craftsman's stall (decision comercios §4): what a villager of a trade sells from its own file,
 * {@code offers/stall/<trade>.json}, every level up to the craftsman's own, so a master shows more
 * than a novice. The forge's weaponsmith sells the mod's weapons, its armourer the shields; a data
 * pack gives any other trade a stall with a file of its own.
 */
public final class WaresStall extends OpenStall {

    /** The folder of the stalls' files, in the offers' ({@code citymustgrow:stall/weaponsmith}). */
    public static final String FOLDER = "stall/";

    WaresStall(Entity seller, ServerPlayer buyer, ResourceId wares, int level) {
        super(seller, buyer);
        for (int at = OwnTrades.FIRST_LEVEL; at <= Math.min(level, OwnTrades.LAST_LEVEL); at++) {
            OwnTrades.of(wares, at).ifPresent(list -> list.forEach(offer -> offer.make().ifPresent(offers::add)));
        }
        colleaguesPrice(seller, buyer);
    }

    /**
     * A smith sells cheaper to a smith (decision aprendizes): what a weaponsmith asks in emeralds
     * comes down by the buyer's rank in the craft ({@link SmithsCraft#price}). Nobody else's price moves.
     */
    private void colleaguesPrice(Entity seller, ServerPlayer buyer) {
        var rank = seller instanceof com.devscafe.citymustgrow.common.actor.Actor smith
                ? Apprentices.taughtBy(smith).filter(craft -> craft.id().equals(SmithsCraft.ID))
                        .map(craft -> Apprentices.rank(buyer, craft.id())).orElse(Rank.NONE)
                : Rank.NONE;
        if (!rank.atLeast(Rank.JOURNEYMAN)) {
            return;
        }
        for (var offer : offers) {
            var asked = offer.getBaseCostA();
            if (asked.is(net.minecraft.world.item.Items.EMERALD)) {
                offer.setSpecialPriceDiff(SmithsCraft.price(asked.getCount(), rank) - asked.getCount());
            }
        }
    }

    /** The file a villager of {@code trade} ({@code minecraft:weaponsmith}) sells from. */
    public static ResourceId wares(ResourceId trade) {
        return ResourceId.of(com.devscafe.citymustgrow.api.CityMustGrowApi.MOD_ID, FOLDER + trade.path());
    }
}
