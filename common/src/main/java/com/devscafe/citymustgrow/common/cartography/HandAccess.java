package com.devscafe.citymustgrow.common.cartography;

import com.devscafe.citymustgrow.core.village.Village;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;

/**
 * Who may use the Cartographer's Hand on a village (decision mao-do-cartografo): its governor,
 * the elected mayor (the vote) or the king who holds the Right to Rule. Every order is checked here
 * on the server; a client that sends orders for a village it does not govern is refused.
 */
@FunctionalInterface
public interface HandAccess {

    boolean governs(ServerPlayer player, Village village);

    /**
     * Until the governance port lands, nobody governs: only an operator in creative mode may use
     * the Hand, so it can be tried out and tested.
     */
    // WAVE2-REINO: Governors.governs(player, village) (the king now, the elected mayor later) replaces this.
    HandAccess PLACEHOLDER = (player, village) -> player.isCreative() && Commands.LEVEL_GAMEMASTERS.check(player.permissions());
}
