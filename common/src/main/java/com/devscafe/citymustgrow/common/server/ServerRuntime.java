package com.devscafe.citymustgrow.common.server;

import com.devscafe.citymustgrow.common.actor.Personas;
import com.devscafe.citymustgrow.common.building.LevelGrowth;
import com.devscafe.citymustgrow.common.content.ContentHolder;
import com.devscafe.citymustgrow.common.defense.LevelDefense;
import com.devscafe.citymustgrow.core.kernel.Every;
import com.devscafe.citymustgrow.core.kernel.TickReport;
import com.devscafe.citymustgrow.core.kernel.TickScheduler;
import com.devscafe.citymustgrow.core.naming.VillageNamer;
import com.devscafe.citymustgrow.core.port.StorehouseTakes;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/**
 * Everything that lives exactly as long as one running server: one {@link DimensionRuntime}
 * per dimension and the scheduler that drives them. Built by {@link #start}, discarded on stop.
 */
public final class ServerRuntime {

    private final Map<ResourceKey<Level>, DimensionRuntime> dimensions;
    /** Merchants at their stalls are checked every 10 s. */
    private static final long MERCHANT_CHECK_TICKS = 200;
    private final TickScheduler scheduler;
    private TickReport lastTick = new TickReport(0, 0, 0);

    private ServerRuntime(Map<ResourceKey<Level>, DimensionRuntime> dimensions, TickScheduler scheduler) {
        this.dimensions = dimensions;
        this.scheduler = scheduler;
    }

    public static ServerRuntime start(MinecraftServer server, SimulationSettings settings, ContentHolder content,
                                      Personas personas, Function<ServerLevel, StorehouseTakes> takes) {
        var namer = VillageNamer.defaults();
        var scheduler = new TickScheduler(System::nanoTime, settings.tickBudgetNanos());
        var dimensions = new LinkedHashMap<ResourceKey<Level>, DimensionRuntime>();
        server.getAllLevels().forEach(level -> {
            var dimension = DimensionRuntime.create(level, content, namer, personas, takes.apply(level));
            dimensions.put(level.dimension(), dimension);
            scheduler.add(dimension::advanceNextVillage);
            scheduler.add(Every.ticks(settings.detectionPeriodTicks(), level::getGameTime, dimension::detectAroundPlayers));
            scheduler.add(Every.ticks(settings.workStepTicks(), level::getGameTime, dimension.physicalWork()::step));
            scheduler.add(Every.ticks(settings.storehouseSyncTicks(), level::getGameTime, dimension::keepStorehouses));
            scheduler.add(Every.ticks(MERCHANT_CHECK_TICKS, level::getGameTime, dimension::keepMerchants));
            scheduler.add(Every.ticks(LevelGrowth.CHECK_PERIOD_TICKS, level::getGameTime, dimension.growth()::check));
            scheduler.add(Every.ticks(LevelDefense.STEP_TICKS, level::getGameTime, dimension.defense()::step));
            scheduler.add(dimension.network()::step);
        });
        return new ServerRuntime(dimensions, scheduler);
    }

    public void tick() {
        lastTick = scheduler.tick();
    }

    public Collection<DimensionRuntime> dimensions() {
        return dimensions.values();
    }

    public Optional<DimensionRuntime> dimension(ResourceKey<Level> key) {
        return Optional.ofNullable(dimensions.get(key));
    }

    public int villageCount() {
        return dimensions.values().stream().mapToInt(dimension -> dimension.villages().all().size()).sum();
    }

    public TickReport lastTick() {
        return lastTick;
    }
}
