package com.devscafe.citymustgrow.common.info;

import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * The board each player last used, so the market asked for from its book ({@code BoardMarketRequest})
 * opens at that board and nowhere else: the player must still stand by it, and it must still be a
 * board. Weak, so a player who leaves is forgotten.
 */
public final class VillageBoards {

    /** A player this far from the board can no longer ask for its market. */
    public static final double REACH = 8;

    private record Used(ServerLevel level, BlockPos at) {
    }

    private final Map<ServerPlayer, Used> used = new WeakHashMap<>();

    /** The player used the board at {@code at}. */
    public void used(ServerPlayer player, BlockPos at) {
        used.put(player, new Used(player.level(), at.immutable()));
    }

    /** The board the player used last, if they still stand by it and it still stands. */
    public Optional<BlockPos> by(ServerPlayer player) {
        var last = used.get(player);
        if (last == null || last.level() != player.level() || !VillageBoardBlocks.bound()
                || !last.level().isLoaded(last.at()) || !last.level().getBlockState(last.at()).is(VillageBoardBlocks.block())
                || player.distanceToSqr(last.at().getCenter()) > REACH * REACH) {
            return Optional.empty();
        }
        return Optional.of(last.at());
    }

    /** Forgets the player (they closed what they opened, or left). */
    public void forget(ServerPlayer player) {
        used.remove(player);
    }
}
