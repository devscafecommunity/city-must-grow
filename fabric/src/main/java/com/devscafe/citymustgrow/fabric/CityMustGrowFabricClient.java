package com.devscafe.citymustgrow.fabric;

import com.devscafe.citymustgrow.client.CityMustGrowClient;
import com.devscafe.citymustgrow.protocol.Handshake;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;

/** Fabric client bootstrap: forwards Fabric client networking events to the shared client root. */
public final class CityMustGrowFabricClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        var client = new CityMustGrowClient();
        // Registering the receiver is what advertises the versioned channel to the server.
        ClientConfigurationNetworking.registerGlobalReceiver(Handshake.TYPE,
                (payload, context) -> client.onHandshake(payload));
        ClientConfigurationConnectionEvents.DISCONNECT.register((handler, minecraft) -> client.onDisconnect());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, minecraft) -> client.onDisconnect());
    }
}
