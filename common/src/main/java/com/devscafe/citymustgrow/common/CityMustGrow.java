package com.devscafe.citymustgrow.common;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.command.DebugCommand;
import com.devscafe.citymustgrow.common.server.ServerRuntime;
import com.devscafe.citymustgrow.common.server.SimulationSettings;
import com.mojang.brigadier.CommandDispatcher;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Composition root shared by both loaders. A loader creates one instance and forwards its
 * lifecycle events here; all wiring of ports to implementations happens in this module.
 */
public final class CityMustGrow {

    public static final Logger LOG = LoggerFactory.getLogger(CityMustGrowApi.MOD_ID);

    private ServerRuntime runtime;

    public CityMustGrow(LoaderPlatform platform) {
        LOG.info("City Must Grow bootstrapping on {}", platform.loaderName());
    }

    public void onServerStarted(MinecraftServer server) {
        runtime = ServerRuntime.start(server, SimulationSettings.defaults());
        LOG.info("City Must Grow simulating {} villages in {} dimensions", runtime.villageCount(), runtime.dimensions().size());
    }

    public void onServerTick(MinecraftServer server) {
        runtime().ifPresent(ServerRuntime::tick);
    }

    public void onServerStopped() {
        runtime = null;
    }

    public void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
        DebugCommand.register(dispatcher, this::runtime);
    }

    private Optional<ServerRuntime> runtime() {
        return Optional.ofNullable(runtime);
    }
}
