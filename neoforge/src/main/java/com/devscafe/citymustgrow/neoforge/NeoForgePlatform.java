package com.devscafe.citymustgrow.neoforge;

import com.devscafe.citymustgrow.common.LoaderPlatform;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

final class NeoForgePlatform implements LoaderPlatform {

    @Override
    public String loaderName() {
        return "NeoForge";
    }

    @Override
    public boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type) {
        return player.connection.hasChannel(type);
    }
}
