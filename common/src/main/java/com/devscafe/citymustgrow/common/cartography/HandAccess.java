package com.devscafe.citymustgrow.common.cartography;

import com.devscafe.citymustgrow.common.governance.Governance;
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

    /** The village's governor by the governance port (decision direito-de-reinar): its king now, its elected mayor later. */
    HandAccess GOVERNOR = (player, village) -> Governance.governors(player.level()).governs(player.getUUID(), village.id());

    /** An operator in creative mode, to try the Hand out and test it on any village. */
    HandAccess OPERATOR = (player, village) -> player.isCreative() && Commands.LEVEL_GAMEMASTERS.check(player.permissions());

    /** Who may use it: the governor, or an operator in creative. */
    HandAccess GOVERNOR_OR_OPERATOR = (player, village) -> GOVERNOR.governs(player, village) || OPERATOR.governs(player, village);
}
