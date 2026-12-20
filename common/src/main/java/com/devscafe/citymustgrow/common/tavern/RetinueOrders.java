package com.devscafe.citymustgrow.common.tavern;

import com.devscafe.citymustgrow.core.tavern.Retinue;
import net.minecraft.server.level.ServerPlayer;

/**
 * What a player told their followers (decision mestre-da-caravana): the caravan master's orders,
 * as the taverns read them when they give bodies, walk them after the player and pay them. With no
 * caravan master everyone follows at their full wage, as before.
 */
public interface RetinueOrders {

    /** Everyone follows, at full wage. */
    RetinueOrders NONE = new RetinueOrders() {
        @Override
        public boolean bodied(ServerPlayer player, Retinue.Member member) {
            return true;
        }

        @Override
        public boolean walks(ServerPlayer player, Retinue.Member member) {
            return true;
        }

        @Override
        public int wage(ServerPlayer player, Retinue.Member member) {
            return member.wage();
        }
    };

    /** Whether {@code player}'s follower {@code member} has a body in the world (not stashed in the caravan). */
    boolean bodied(ServerPlayer player, Retinue.Member member);

    /** Whether their body walks after the player; else it holds its ground. */
    boolean walks(ServerPlayer player, Retinue.Member member);

    /** What they are paid each day. */
    int wage(ServerPlayer player, Retinue.Member member);
}
