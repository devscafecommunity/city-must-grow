package com.devscafe.citymustgrow.common.server;

import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.devscafe.citymustgrow.core.app.SimulationService;
import com.devscafe.citymustgrow.core.app.VillageFounder;
import com.devscafe.citymustgrow.core.kernel.TickReport;
import com.devscafe.citymustgrow.core.kernel.TickScheduler;
import com.devscafe.citymustgrow.core.port.GameClock;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * Everything that lives exactly as long as one running server: the village repository, the
 * use cases and the scheduler that drives them. Built by {@link #start}, discarded on stop.
 *
 * <p>Villages are currently stored with the overworld; per-dimension storage arrives together
 * with village detection.
 */
public final class ServerRuntime {

    private final VillageRepository villages;
    private final VillageFounder founder;
    private final TickScheduler scheduler;
    private TickReport lastTick = new TickReport(0, 0, 0);

    private ServerRuntime(VillageRepository villages, VillageFounder founder, TickScheduler scheduler) {
        this.villages = villages;
        this.founder = founder;
        this.scheduler = scheduler;
    }

    public static ServerRuntime start(MinecraftServer server, SimulationSettings settings) {
        ServerLevel overworld = server.overworld();
        VillagesSavedData villages = overworld.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE);
        GameClock clock = overworld::getGameTime;

        var scheduler = new TickScheduler(System::nanoTime, settings.tickBudgetNanos());
        var simulation = new SimulationService(villages, clock, settings.simulator());
        scheduler.add(simulation::advanceNext);

        return new ServerRuntime(villages, new VillageFounder(villages, clock, overworld.getSeed()), scheduler);
    }

    public void tick() {
        lastTick = scheduler.tick();
    }

    public VillageRepository villages() {
        return villages;
    }

    public VillageFounder founder() {
        return founder;
    }

    public TickReport lastTick() {
        return lastTick;
    }
}
