package com.devscafe.citymustgrow.fabric;

import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.content.ContentReloadListener;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.server.packs.PackType;

/** Fabric bootstrap: forwards Fabric API events to the shared composition root. */
public final class CityMustGrowFabric implements ModInitializer {

    @Override
    public void onInitialize() {
        var mod = new CityMustGrow(new FabricPlatform());
        ServerLifecycleEvents.SERVER_STARTED.register(mod::onServerStarted);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> mod.onServerStopped());
        ServerTickEvents.END_SERVER_TICK.register(mod::onServerTick);
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) ->
                mod.registerCommands(dispatcher));
        ResourceLoader.get(PackType.SERVER_DATA).registerReloader(ContentReloadListener.ID, mod.reloadListener());
    }
}
