package com.devscafe.citymustgrow.common.map;

import java.util.Optional;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;

/**
 * The kingdom's map is sold by cartographers from their second level (journeymen draw maps of the
 * land), for emeralds and a compass, as they sell their explorer maps.
 */
public final class KingdomMapTrade {

    /** The level from which a cartographer sells it. */
    static final int FROM_LEVEL = 2;
    static final int EMERALDS = 10;
    static final int MAX_USES = 4;
    static final int XP = 10;

    private KingdomMapTrade() {
    }

    /** The offer the trade adds at {@code level}, if any. */
    public static Optional<MerchantOffer> offerFor(ResourceKey<VillagerProfession> profession, int level) {
        if (!VillagerProfession.CARTOGRAPHER.equals(profession) || level != FROM_LEVEL) {
            return Optional.empty();
        }
        return Optional.of(new MerchantOffer(new ItemCost(Items.EMERALD, EMERALDS), Optional.of(new ItemCost(Items.COMPASS, 1)),
                new ItemStack(KingdomMapItem.get()), MAX_USES, XP, 0.2F));
    }
}
