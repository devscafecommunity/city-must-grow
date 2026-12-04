package com.devscafe.citymustgrow.neoforge;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.connection.HandshakeTask;
import com.devscafe.citymustgrow.common.content.ContentReloadListener;
import com.devscafe.citymustgrow.common.trade.PriceReloadListener;
import com.devscafe.citymustgrow.protocol.Handshake;
import com.devscafe.citymustgrow.protocol.ProtocolVersion;
import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** NeoForge bootstrap: forwards NeoForge events to the shared composition root. */
@Mod(CityMustGrowApi.MOD_ID)
public final class CityMustGrowNeoForge {

    public CityMustGrowNeoForge(IEventBus modBus) {
        var mod = new CityMustGrow(new NeoForgePlatform());
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(ServerStartedEvent.class, event -> mod.onServerStarted(event.getServer()));
        bus.addListener(ServerStoppedEvent.class, event -> mod.onServerStopped());
        bus.addListener(ServerTickEvent.Post.class, event -> mod.onServerTick(event.getServer()));
        bus.addListener(RegisterCommandsEvent.class, event -> mod.registerCommands(event.getDispatcher()));
        bus.addListener(AddServerReloadListenersEvent.class,
                event -> event.addListener(ContentReloadListener.ID, mod.reloadListener()));
        bus.addListener(AddServerReloadListenersEvent.class,
                event -> event.addListener(PriceReloadListener.ID, mod.priceReloadListener()));
        bus.addListener(PlayerInteractEvent.EntityInteract.class, event -> {
            var result = mod.onEntityUse(event.getEntity(), event.getHand(), event.getTarget());
            if (result != InteractionResult.PASS) {
                event.setCanceled(true);
                event.setCancellationResult(result);
            }
        });
        registerConnection(modBus);
    }

    /**
     * NeoForge refuses, during negotiation, clients without a non-optional channel of this mod or on
     * another {@code versioned} version, with its own message; the task then announces the server.
     */
    private static void registerConnection(IEventBus modBus) {
        // Client handler lives in CityMustGrowNeoForgeClient (RegisterClientPayloadHandlersEvent).
        modBus.addListener(RegisterPayloadHandlersEvent.class, event -> event.registrar(CityMustGrowApi.MOD_ID)
                .versioned(Integer.toString(ProtocolVersion.CURRENT))
                .configurationToClient(Handshake.TYPE, Handshake.CODEC));
        modBus.addListener(RegisterConfigurationTasksEvent.class, event -> event.register(new HandshakeTask()));
    }
}
