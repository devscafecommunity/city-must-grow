package com.devscafe.citymustgrow.common.reading;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * A port for whoever weighs what a player carries (decision livros §4): what a stack is worth, in
 * emeralds, and whether it is something its owner is in the middle of (a book with their bookmark).
 * Skill books answer it ({@link Readings#VALUABLES}); other valuables may later.
 */
// Bandits (common.bandit.PlayerValuables) weigh it; bandits choosing what to steal (and the "desvantagem" comparison) can weigh a
// player's inventory through Readings.VALUABLES: a book in progress is worth more to its reader than
// its price; after taking a stack, call Readings.THEFT.stolen(victim, stack) so the reader is told.
public interface ValuableItems {

    /** What {@code stack} is worth, in emeralds; 0 for what this port does not know. */
    int worth(ItemStack stack);

    /** Whether {@code owner} is in the middle of {@code stack} (reading it). */
    boolean inProgress(ServerPlayer owner, ItemStack stack);
}
