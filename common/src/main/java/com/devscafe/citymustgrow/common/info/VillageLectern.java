package com.devscafe.citymustgrow.common.info;

import java.util.function.BiPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LecternBlock;

/**
 * The village's lectern: the one place where a player reads everything about a village (its level
 * and what the next asks, its needs, its tree, its works, its stock, its chronicle). Using an empty
 * lectern on a village's land opens that village's book. It shows; it does not command.
 *
 * <p>Vanilla is left alone wherever it has something to do: a lectern holding a book opens that
 * book, a book in hand is placed on it, and sneaking uses whatever is in hand (and opens the
 * market at the librarian's stall).
 */
public final class VillageLectern {

    private VillageLectern() {
    }

    /** Whether this use is a player wanting to read at an empty lectern, on either side of the connection. */
    public static boolean reads(Player player, InteractionHand hand, BlockPos pos) {
        if (hand != InteractionHand.MAIN_HAND || player.isShiftKeyDown() || player.isSpectator()) {
            return false;
        }
        var state = player.level().getBlockState(pos);
        return state.is(Blocks.LECTERN) && !state.getValue(LecternBlock.HAS_BOOK)
                && !player.getMainHandItem().is(ItemTags.LECTERN_BOOKS);
    }

    /**
     * Loader hook for players using a block. On the server, {@code open} sends the book of the
     * village the lectern stands in and says whether there was one; with none, vanilla goes on.
     * The client cannot know, so it leaves the answer to the server instead of guessing a result.
     */
    public static InteractionResult use(Player player, InteractionHand hand, BlockPos pos,
                                        BiPredicate<ServerPlayer, BlockPos> open) {
        if (!reads(player, hand, pos)) {
            return InteractionResult.PASS;
        }
        if (!(player instanceof ServerPlayer reader)) {
            return InteractionResult.SUCCESS;
        }
        return open.test(reader, pos) ? InteractionResult.SUCCESS : InteractionResult.PASS;
    }
}
