package com.devscafe.citymustgrow.neoforge;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.client.CityMustGrowClient;
import com.devscafe.citymustgrow.client.actor.ActorRenderer;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.ActorType;
import com.devscafe.citymustgrow.protocol.Handshake;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;

/** NeoForge client bootstrap, loaded only on the physical client: forwards to the shared client root. */
@Mod(value = CityMustGrowApi.MOD_ID, dist = Dist.CLIENT)
public final class CityMustGrowNeoForgeClient {

    public CityMustGrowNeoForgeClient(IEventBus modBus) {
        var client = new CityMustGrowClient();
        modBus.addListener(RegisterClientPayloadHandlersEvent.class,
                event -> event.register(Handshake.TYPE, (payload, context) -> client.onHandshake(payload)));
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> client.onDisconnect());
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class,
                event -> event.<Actor>registerEntityRenderer(ActorType.get(), ActorRenderer::new));
    }
}
