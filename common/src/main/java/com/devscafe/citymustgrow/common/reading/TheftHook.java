package com.devscafe.citymustgrow.common.reading;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * What a theft tells (decision livros §4): {@code taken} was stolen from {@code victim}. Only the
 * port for now; whoever steals (the bandits) calls it. The book keeps its bookmark: the reader who
 * gets it back goes on; anyone else who opens it starts over.
 */
@FunctionalInterface
public interface TheftHook {

    void stolen(ServerPlayer victim, ItemStack taken);
}
