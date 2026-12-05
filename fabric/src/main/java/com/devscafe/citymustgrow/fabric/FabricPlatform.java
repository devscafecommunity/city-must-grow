package com.devscafe.citymustgrow.fabric;

import com.devscafe.citymustgrow.common.LoaderPlatform;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

final class FabricPlatform implements LoaderPlatform {

    @Override
    public String loaderName() {
        return "Fabric";
    }

    @Override
    public boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type) {
        return ServerPlayNetworking.canSend(player, type);
    }
}
