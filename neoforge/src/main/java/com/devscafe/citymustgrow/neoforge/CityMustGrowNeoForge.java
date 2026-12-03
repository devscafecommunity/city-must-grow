package com.devscafe.citymustgrow.neoforge;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.content.ContentReloadListener;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** NeoForge bootstrap: forwards NeoForge events to the shared composition root. */
@Mod(CityMustGrowApi.MOD_ID)
public final class CityMustGrowNeoForge {

    public CityMustGrowNeoForge() {
        var mod = new CityMustGrow(new NeoForgePlatform());
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(ServerStartedEvent.class, event -> mod.onServerStarted(event.getServer()));
        bus.addListener(ServerStoppedEvent.class, event -> mod.onServerStopped());
        bus.addListener(ServerTickEvent.Post.class, event -> mod.onServerTick(event.getServer()));
        bus.addListener(RegisterCommandsEvent.class, event -> mod.registerCommands(event.getDispatcher()));
        bus.addListener(AddServerReloadListenersEvent.class,
                event -> event.addListener(ContentReloadListener.ID, mod.reloadListener()));
    }
}
