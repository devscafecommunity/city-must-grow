package com.devscafe.citymustgrow.fabric;

import com.devscafe.citymustgrow.client.CityMustGrowClient;
import com.devscafe.citymustgrow.client.actor.ActorRenderer;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.ActorType;
import com.devscafe.citymustgrow.protocol.Handshake;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.renderer.entity.EntityRenderers;

/** Fabric client bootstrap: forwards Fabric client networking events to the shared client root. */
public final class CityMustGrowFabricClient implements ClientModInitializer {

    private static CityMustGrowClient client;

    /** The running client root, for client GameTests (null before the client initializes). */
    public static CityMustGrowClient client() {
        return client;
    }

    @Override
    public void onInitializeClient() {
        var client = new CityMustGrowClient();
        CityMustGrowFabricClient.client = client;
        // Registering the receiver is what advertises the versioned channel to the server.
        ClientConfigurationNetworking.registerGlobalReceiver(Handshake.TYPE,
                (payload, context) -> client.onHandshake(payload));
        ClientConfigurationConnectionEvents.DISCONNECT.register((handler, minecraft) -> client.onDisconnect());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, minecraft) -> client.onDisconnect());
        // Public on Fabric through Fabric API's transitive access wideners.
        EntityRenderers.<Actor>register(ActorType.get(), ActorRenderer::new);
    }
}
