package com.devscafe.citymustgrow.common;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/** Port implemented by each loader module; the only loader-specific surface seen by common. */
public interface LoaderPlatform {

    String loaderName();

    /** Whether the player's client takes this payload (it announced the channel); loaders refuse to send it otherwise. */
    default boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type) {
        return true;
    }
}
