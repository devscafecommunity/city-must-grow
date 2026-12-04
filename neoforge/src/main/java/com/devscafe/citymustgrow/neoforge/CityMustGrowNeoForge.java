package com.devscafe.citymustgrow.neoforge;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.content.ContentReloadListener;
import com.devscafe.citymustgrow.common.trade.PriceReloadListener;
import net.minecraft.world.InteractionResult;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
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
        bus.addListener(AddServerReloadListenersEvent.class,
                event -> event.addListener(PriceReloadListener.ID, mod.priceReloadListener()));
        bus.addListener(PlayerInteractEvent.EntityInteract.class, event -> {
            var result = mod.onEntityUse(event.getEntity(), event.getHand(), event.getTarget());
            if (result != InteractionResult.PASS) {
                event.setCanceled(true);
                event.setCancellationResult(result);
            }
        });
    }
}
