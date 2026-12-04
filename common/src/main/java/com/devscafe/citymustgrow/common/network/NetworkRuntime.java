package com.devscafe.citymustgrow.common.network;

import com.devscafe.citymustgrow.common.content.ContentHolder;
import com.devscafe.citymustgrow.common.persistence.NetworkSavedData;
import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.devscafe.citymustgrow.core.app.NetworkService;
import com.devscafe.citymustgrow.core.app.RoadPlanning;
import com.devscafe.citymustgrow.core.kernel.Every;
import com.devscafe.citymustgrow.core.network.Link;
import com.devscafe.citymustgrow.core.network.NetworkSettings;
import com.devscafe.citymustgrow.core.network.RoadPlanner;
import com.devscafe.citymustgrow.core.network.RoadPoint;
import com.devscafe.citymustgrow.core.network.VillageNetwork;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerLevel;

/**
 * The village network of one dimension wired to the world: trading days in lockstep with the
 * villages (abstract, runs whether or not anyone is near), road planning between friends, and
 * paving of those roads where a player is around. One scheduler job, {@link #step()}, drives it all.
 */
public final class NetworkRuntime {

    /** Roads are planned at most every 10 seconds, one per time. */
    private static final int PLAN_PERIOD_TICKS = 200;
    /** Roads are paved a stretch at a time, once a second. */
    private static final int PAVE_PERIOD_TICKS = 20;
    private static final int COLUMNS_PER_PAVE = 32;

    private final NetworkSavedData data;
    private final NetworkService service;
    private final RoadPlanning planning;
    private final LevelRoadGround ground;
    private final LevelRoads roads;
    private final NetworkSettings settings;
    private final Runnable planJob;
    private final Runnable paveJob;
    private final Map<Link, Integer> paveCursor = new HashMap<>();
    private int nextRoad;

    private NetworkRuntime(ServerLevel level, NetworkSavedData data, NetworkService service, RoadPlanning planning,
                           NetworkSettings settings) {
        this.data = data;
        this.service = service;
        this.planning = planning;
        this.settings = settings;
        this.ground = new LevelRoadGround(level);
        this.roads = new LevelRoads(level);
        this.planJob = Every.ticks(PLAN_PERIOD_TICKS, level::getGameTime, () -> planning.planNext(ground));
        this.paveJob = Every.ticks(PAVE_PERIOD_TICKS, level::getGameTime, this::paveSome);
    }

    public static NetworkRuntime create(ServerLevel level, VillagesSavedData villages, ContentHolder content,
                                        Consumer<Village> syncFromWorld) {
        var settings = NetworkSettings.defaults();
        NetworkSavedData data = level.getDataStorage().computeIfAbsent(NetworkSavedData.TYPE);
        var service = new NetworkService(villages, data, level::getGameTime, content::simulator,
                () -> content.content().economy(), settings, syncFromWorld);
        var planning = new RoadPlanning(villages, data, new RoadPlanner(RoadPlanner.Settings.defaults()), settings);
        return new NetworkRuntime(level, data, service, planning, settings);
    }

    /** Scheduler job: trade when a day has passed, plan a road now and then, pave a stretch. */
    public void step() {
        service.advance();
        planJob.run();
        paveJob.run();
    }

    public VillageNetwork network() {
        return data.network();
    }

    public NetworkSettings settings() {
        return settings;
    }

    /** Sends the village's spare goods to its neighbours now; returns the caravans that set off. */
    public int tradeNow(VillageId village) {
        return service.tradeNow(village);
    }

    /** Makes the caravans to or from the village arrive now; returns how many did. */
    public int arriveNow(VillageId village) {
        return service.arriveNow(village);
    }

    /** Plans the village's roads to all its neighbours now; returns the links that got one. */
    public List<Link> planRoads(VillageId village) {
        return planning.planFor(village, ground);
    }

    /** Paves every loaded column of the road between two villages now; returns the blocks paved. */
    public int paveNow(Link link) {
        return network().road(link)
                .map(road -> road.pavable(settings.plazaClearance()).stream().mapToInt(roads::pave).sum())
                .orElse(0);
    }

    /** Forgets a village (and its caravans): used when a village is removed. */
    public void forget(VillageId village) {
        network().forget(village);
        data.changed();
    }

    /** Paves up to {@link #COLUMNS_PER_PAVE} columns of one road, taking the roads in turn. */
    private void paveSome() {
        var planned = List.copyOf(network().roads().entrySet());
        if (planned.isEmpty()) {
            return;
        }
        var entry = planned.get(Math.floorMod(nextRoad++, planned.size()));
        List<RoadPoint> columns = entry.getValue().pavable(settings.plazaClearance());
        if (columns.isEmpty()) {
            return;
        }
        int from = paveCursor.getOrDefault(entry.getKey(), 0);
        for (int i = 0; i < Math.min(COLUMNS_PER_PAVE, columns.size()); i++) {
            roads.pave(columns.get((from + i) % columns.size()));
        }
        paveCursor.put(entry.getKey(), (from + COLUMNS_PER_PAVE) % columns.size());
    }
}
