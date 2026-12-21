package com.devscafe.citymustgrow.common.commerce;

import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.Townsfolk;
import com.devscafe.citymustgrow.common.profession.OwnTrades;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/**
 * Who sells over a stall of their own (decision comercios): the horse dealer ({@link HorseStall})
 * and any craftsman whose trade has a stall file ({@link WaresStall}: the weaponsmith, the armourer).
 * A plain use opens the stall; a use while sneaking leaves them to their card, as anyone's.
 */
public final class Stalls {

    private Stalls() {
    }

    /** Loader hook (a player uses an entity): {@code PASS} unless this use opened (or will open) a stall. */
    public static InteractionResult onEntityUse(Player player, InteractionHand hand, Entity target) {
        if (!(target instanceof Actor seller) || !seller.townsfolk() || seller.child() || player.isSecondaryUseActive()) {
            return InteractionResult.PASS;
        }
        boolean dealer = HorseDealers.isDealer(seller);
        var wares = Townsfolk.tradeId(seller.getVillagerData().profession()).map(WaresStall::wares).filter(OwnTrades::has);
        if (!dealer && wares.isEmpty()) {
            return InteractionResult.PASS;
        }
        if (!(player instanceof ServerPlayer buyer) || !(player.level() instanceof ServerLevel level)) {
            return InteractionResult.SUCCESS;
        }
        if (hand != InteractionHand.MAIN_HAND || buyer.isSpectator() || !Commerce.on(level)) {
            return InteractionResult.PASS;
        }
        return stall(seller, buyer, dealer, wares).open(seller.getDisplayName().copy()
                .append(Component.translatable("citymustgrow.stall.title"))) ? InteractionResult.SUCCESS : InteractionResult.PASS;
    }

    private static OpenStall stall(Actor seller, ServerPlayer buyer, boolean dealer, Optional<com.devscafe.citymustgrow.api.ResourceId> wares) {
        return dealer ? HorseDealers.stall(seller, buyer)
                : new WaresStall(seller, buyer, wares.orElseThrow(), seller.getVillagerData().level());
    }
}
