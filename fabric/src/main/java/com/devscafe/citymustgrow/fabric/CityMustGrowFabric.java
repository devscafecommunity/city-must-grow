package com.devscafe.citymustgrow.fabric;

import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.connection.ClientRequirement;
import com.devscafe.citymustgrow.common.connection.HandshakeTask;
import com.devscafe.citymustgrow.common.content.ContentReloadListener;
import com.devscafe.citymustgrow.common.trade.PriceReloadListener;
import com.devscafe.citymustgrow.protocol.Handshake;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationNetworking;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.InteractionResult;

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
        ResourceLoader.get(PackType.SERVER_DATA).registerReloader(PriceReloadListener.ID, mod.priceReloadListener());
        // Fabric fires for both interact packets; the positioned one (hit != null) always precedes the plain one.
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
                hit == null ? mod.onEntityUse(player, hand, entity) : InteractionResult.PASS);
        registerConnection();
    }

    /**
     * Fabric has no channel versioning of its own: the version lives in the channel id, so a client
     * that cannot receive this build's {@link Handshake} lacks the mod or runs another version.
     */
    private static void registerConnection() {
        PayloadTypeRegistry.configurationS2C().register(Handshake.TYPE, Handshake.CODEC);
        ServerConfigurationConnectionEvents.CONFIGURE.register((handler, server) -> {
            if (ServerConfigurationNetworking.canSend(handler, Handshake.TYPE)) {
                handler.addTask(new HandshakeTask());
            } else {
                handler.disconnect(ClientRequirement.missingClient());
            }
        });
    }
}
