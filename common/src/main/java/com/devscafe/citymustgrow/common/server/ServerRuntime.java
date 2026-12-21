package com.devscafe.citymustgrow.common.server;

import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.config.ServerConfig;
import com.devscafe.citymustgrow.core.app.Switches;
import com.devscafe.citymustgrow.common.actor.Personas;
import com.devscafe.citymustgrow.common.building.LevelFastGrowth;
import com.devscafe.citymustgrow.common.building.LevelRepairs;
import com.devscafe.citymustgrow.common.building.LevelGrowth;
import com.devscafe.citymustgrow.common.care.LevelCare;
import com.devscafe.citymustgrow.common.census.LevelCensus;
import com.devscafe.citymustgrow.common.content.ContentHolder;
import com.devscafe.citymustgrow.common.defense.LevelDefense;
import com.devscafe.citymustgrow.core.kernel.Backoff;
import com.devscafe.citymustgrow.common.colony.CartographerTraining;
import com.devscafe.citymustgrow.common.trade.LevelGrievances;
import com.devscafe.citymustgrow.core.kernel.Every;
import com.devscafe.citymustgrow.core.kernel.TickReport;
import com.devscafe.citymustgrow.core.kernel.TickScheduler;
import com.devscafe.citymustgrow.core.naming.VillageNamer;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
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
    /** The HUD's village status is refreshed once a second. */
    private static final long STATUS_PERIOD_TICKS = 20;
    /** Merchants at their stalls are checked every 10 s. */
    private static final long MERCHANT_CHECK_TICKS = 200;
    /** Colony searches advance every five seconds (a few candidates at a time). */
    private static final int COLONY_PERIOD_TICKS = 100;
    /** Craftsmen's levels and the villages' own needs are looked at every ten seconds. */
    private static final int CRAFTING_PERIOD_TICKS = 200;
    /** How often works are checked for having stalled (every minute). */
    private static final long WORK_CHECK_TICKS = 1_200;
    private final TickScheduler scheduler;
    private final long budgetNanos;
    private TickReport lastTick = new TickReport(0, 0, 0);
    private boolean ultra;
    private long currentBudget;
    private long deferred;

    private ServerRuntime(Map<ResourceKey<Level>, DimensionRuntime> dimensions, TickScheduler scheduler, long budgetNanos) {
        this.dimensions = dimensions;
        this.scheduler = scheduler;
        this.budgetNanos = budgetNanos;
    }

    public static ServerRuntime start(MinecraftServer server, SimulationSettings settings, ContentHolder content,
                                      Supplier<ServerConfig> config, Personas personas,
                                      Function<ServerLevel, LevelGrievances> grievances,
                                      java.util.function.Consumer<DimensionRuntime> social) {
        var namer = VillageNamer.defaults();
        var scheduler = new TickScheduler(System::nanoTime, settings.tickBudgetNanos(), ServerRuntime::jobFailed);
        var dimensions = new LinkedHashMap<ResourceKey<Level>, DimensionRuntime>();
        server.getAllLevels().forEach(level -> {
            var dimension = DimensionRuntime.create(level, content, config,
                    () -> dimensions.values().stream().mapToInt(DimensionRuntime::worksUnderway).sum(), namer, personas);
            dimensions.put(level.dimension(), dimension);
            var name = level.dimension().identifier().toString();
            BiFunction<Switches.System, Runnable, Runnable> gated = (system, job) -> () -> {
                if (config.get().switches().enabled(system, name)) {
                    job.run();
                }
            };
            scheduler.add(dimension::advanceNextVillage); // the economy; its villages are switched one by one
            scheduler.add(Every.ticks(settings.detectionPeriodTicks(), level::getGameTime, () -> {
                if (config.get().switches().dimensionEnabled(name)) {
                    dimension.detectAroundPlayers();
                }
            }));
            scheduler.add(Every.ticks(settings.workStepTicks(), level::getGameTime,
                    gated.apply(Switches.System.CONSTRUCTION, dimension.physicalWork()::step)));
            scheduler.add(Every.ticks(settings.storehouseSyncTicks(), level::getGameTime, dimension::keepStorehouses));
            scheduler.add(Every.ticks(WORK_CHECK_TICKS, level::getGameTime,
                    gated.apply(Switches.System.CONSTRUCTION, dimension::abandonStalledWorks)));
            scheduler.add(Every.ticks(MERCHANT_CHECK_TICKS, level::getGameTime,
                    gated.apply(Switches.System.TRADE, dimension::keepMerchants)));
            scheduler.add(Every.ticks(STATUS_PERIOD_TICKS, level::getGameTime, dimension::broadcastStatus));
            scheduler.add(Every.ticks(LevelGrowth.CHECK_PERIOD_TICKS, level::getGameTime,
                    gated.apply(Switches.System.CONSTRUCTION, dimension.growth()::check)));
            scheduler.add(Every.ticks(LevelGrowth.PLOT_PERIOD_TICKS, level::getGameTime,
                    gated.apply(Switches.System.CONSTRUCTION, dimension.growth()::setAsideTownHalls)));
            scheduler.add(Every.ticks(LevelDefense.STEP_TICKS, level::getGameTime,
                    gated.apply(Switches.System.DEFENSE, dimension.defense()::step)));
            scheduler.add(gated.apply(Switches.System.DEFENSE, dimension.defense()::holdIndoors));
            scheduler.add(Every.ticks(com.devscafe.citymustgrow.common.defense.FoundingTruce.STEP_TICKS, level::getGameTime,
                    gated.apply(Switches.System.DEFENSE, () -> dimension.truce().step())));
            scheduler.add(Every.ticks(LevelCare.STEP_TICKS, level::getGameTime,
                    gated.apply(Switches.System.DEFENSE, dimension.care()::step)));
            scheduler.add(Every.ticks(LevelCensus.STEP_TICKS, level::getGameTime, dimension.census()::step));
            scheduler.add(Every.ticks(com.devscafe.citymustgrow.common.social.VillagerSocial.STEP_TICKS, level::getGameTime,
                    () -> social.accept(dimension)));
            scheduler.add(gated.apply(Switches.System.NETWORK, dimension.network()::step));
            scheduler.add(Every.ticks(CRAFTING_PERIOD_TICKS, level::getGameTime,
                    gated.apply(Switches.System.ECONOMY, dimension::observeCrafting)));
            scheduler.add(Every.ticks(LevelFastGrowth.STEP_TICKS, level::getGameTime,
                    gated.apply(Switches.System.CONSTRUCTION, dimension.fastGrowth()::step)));
            scheduler.add(Every.ticks(LevelRepairs.STEP_TICKS, level::getGameTime,
                    gated.apply(Switches.System.CONSTRUCTION, dimension.repairs()::step)));
            scheduler.add(Every.ticks(LevelRepairs.WEATHER_TICKS, level::getGameTime,
                    gated.apply(Switches.System.CONSTRUCTION, () -> dimension.repairs().weather())));
            var grudges = grievances.apply(level);
            scheduler.add(Every.ticks(LevelGrievances.STEP_TICKS, level::getGameTime,
                    gated.apply(Switches.System.TRADE, grudges::step)));
            scheduler.add(Every.ticks(CartographerTraining.LESSON_TICKS, level::getGameTime,
                    gated.apply(Switches.System.ECONOMY, dimension.training()::lessons)));
            scheduler.add(Every.ticks(COLONY_PERIOD_TICKS, level::getGameTime,
                    gated.apply(Switches.System.NETWORK, dimension::colonize)));
            scheduler.add(Every.ticks(com.devscafe.citymustgrow.common.order.LevelOrders.STEP_TICKS, level::getGameTime,
                    gated.apply(Switches.System.TRADE, () -> dimension.orders().step())));
        });
        return new ServerRuntime(dimensions, scheduler, settings.tickBudgetNanos());
    }

    /** Failures already logged with their stack trace, by message: a failing job is told once, not every tick. */
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    /**
     * A City Must Grow job failed: logged (with its stack trace the first time) and skipped, so a bug
     * in one system never stops the server. The other systems go on.
     */
    private static void jobFailed(RuntimeException failure) {
        String key = failure.getClass().getName() + ": " + failure.getMessage();
        if (REPORTED.add(key)) {
            CityMustGrow.LOG.error("A City Must Grow job failed and was skipped; the game goes on", failure);
        } else {
            CityMustGrow.LOG.debug("City Must Grow job failed again: {}", key);
        }
    }

    /**
     * One server tick. The mod's time budget gives way when the server struggles ({@link Backoff}):
     * ticks that take a good part of their period leave less time for the mod, and the budget
     * comes back as the server recovers. Jobs that did not fit in a tick wait for the next one
     * (counted in {@link #deferredJobs()}), served in turn so none starves.
     *
     * @param averageTickNanos how long the server's ticks have been taking
     * @param periodNanos how long a tick may take at the current tick rate
     */
    public void tick(long averageTickNanos, long periodNanos) {
        long budget = Backoff.budget(budgetNanos, averageTickNanos, periodNanos);
        scheduler.budget(budget);
        currentBudget = budget;
        lastTick = scheduler.tick();
        deferred += lastTick.jobsPending();
    }

    /** The time budget in use this tick, after backing off. */
    public long currentBudgetNanos() {
        return currentBudget;
    }

    /** Job turns that had to wait for a later tick since the server started. */
    public long deferredJobs() {
        return deferred;
    }

    /**
     * Debug ultra tick is on: only the game's own tick rate changes (set by the command), so the
     * whole world speeds up together. The mod keeps its time budget and its work speed: running
     * every job unbudgeted made each tick heavier, so the server managed fewer ticks a second and
     * only the mod's workers looked faster (fifth playtest).
     */
    public void ultraTick(boolean on) {
        ultra = on;
        dimensions.values().forEach(dimension -> dimension.physicalWork().speed(1));
    }

    public boolean ultraTick() {
        return ultra;
    }

    /** Debug fast growth in every dimension ({@link LevelFastGrowth}). */
    public void fastGrowth(boolean on) {
        dimensions.values().forEach(dimension -> dimension.fastGrowth().on(on));
    }

    public boolean fastGrowth() {
        return dimensions.values().stream().anyMatch(dimension -> dimension.fastGrowth().on());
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
