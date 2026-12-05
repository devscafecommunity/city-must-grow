package com.devscafe.citymustgrow.common.network;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.actor.Personas;
import com.devscafe.citymustgrow.common.building.LevelItemGroups;
import com.devscafe.citymustgrow.common.content.ContentHolder;
import com.devscafe.citymustgrow.common.defense.Allies;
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
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerLevel;

/**
 * The village network of one dimension wired to the world: trading days in lockstep with the
 * villages (abstract, runs whether or not anyone is near), road planning between friends (and
 * re-planning of roads first planned across unloaded land), paving of those roads where a player
 * is around (bridges paid in logs by the two villages), and caravans walked for real along them
 * when both villages are loaded. One scheduler job, {@link #step()}, drives it all.
 *
 * <p>Also the defense's view of the relations ({@link Allies}): friends lend each other guards,
 * and helping makes friends.
 */
public final class NetworkRuntime implements Allies {

    /** Roads are planned at most every 10 seconds, one per time. */
    private static final int PLAN_PERIOD_TICKS = 200;
    /** Roads are paved a stretch at a time, once a second. */
    private static final int PAVE_PERIOD_TICKS = 20;
    private static final int COLUMNS_PER_PAVE = 32;
    /** Caravans on the road are walked (or spawned) once a second. */
    private static final int WALK_PERIOD_TICKS = 20;
    private static final ResourceId LOGS = ResourceId.parse("minecraft:logs");

    private final NetworkSavedData data;
    private final NetworkService service;
    private final RoadPlanning planning;
    private final LevelRoadGround ground;
    private final LevelRoads roads;
    private final Supplier<NetworkSettings> settings;
    private final VillagesSavedData villages;
    private final CaravanWalkers walkers;
    private final LevelItemGroups groups = new LevelItemGroups();
    private final Runnable planJob;
    private final Runnable paveJob;
    private final Runnable walkJob;
    private final Map<Link, Integer> paveCursor = new HashMap<>();
    private int nextRoad;

    private NetworkRuntime(ServerLevel level, NetworkSavedData data, NetworkService service, RoadPlanning planning,
                           Supplier<NetworkSettings> settings, VillagesSavedData villages, Personas personas) {
        this.data = data;
        this.service = service;
        this.planning = planning;
        this.settings = settings;
        this.villages = villages;
        this.ground = new LevelRoadGround(level);
        this.roads = new LevelRoads(level);
        this.walkers = new CaravanWalkers(level, villages, personas);
        this.planJob = Every.ticks(PLAN_PERIOD_TICKS, level::getGameTime, () -> {
            planning.planNext(ground);
            planning.replanNextBlind(ground);
        });
        this.paveJob = Every.ticks(PAVE_PERIOD_TICKS, level::getGameTime, this::paveSome);
        this.walkJob = Every.ticks(WALK_PERIOD_TICKS, level::getGameTime,
                () -> walkers.step(network(), service, settings.get().plazaClearance()));
    }

    /**
     * @param works     units of a material each village's next building still lacks (it asks for them)
     * @param personas  for the caravaneers walked along the roads
     */
    public static NetworkRuntime create(ServerLevel level, VillagesSavedData villages, ContentHolder content,
                                        Consumer<Village> syncFromWorld, BiFunction<Village, ResourceId, Long> works,
                                        Personas personas) {
        Supplier<NetworkSettings> settings = () -> content.content().network();
        NetworkSavedData data = level.getDataStorage().computeIfAbsent(NetworkSavedData.TYPE);
        var service = new NetworkService(villages, data, level::getGameTime, content::simulator,
                () -> content.content().economy(), settings, syncFromWorld, works)
                .withWindfalls(() -> content.content().windfalls())
                .withMarket(() -> content.market().get());
        var planning = new RoadPlanning(villages, data, new RoadPlanner(RoadPlanner.Settings.defaults()), settings);
        return new NetworkRuntime(level, data, service, planning, settings, villages, personas);
    }

    /** Scheduler job: trade when a day has passed, plan a road now and then, pave a stretch, walk caravans. */
    public void step() {
        service.advance();
        planJob.run();
        paveJob.run();
        walkJob.run();
    }

    public VillageNetwork network() {
        return data.network();
    }

    /** Where this dimension's network is persisted (its lineages are kept there too). */
    public NetworkSavedData store() {
        return data;
    }

    public NetworkSettings settings() {
        return settings.get();
    }

    /** Caravans being walked along a road right now. */
    public int caravansWalking() {
        return walkers.walking();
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
                .map(road -> road.pavable(settings.get().plazaClearance()).stream()
                        .mapToInt(point -> roads.pave(point, () -> payBridge(link))).sum())
                .orElse(0);
    }

    /** Forgets a village (and its caravans): used when a village is removed. */
    public void forget(VillageId village) {
        network().forget(village);
        data.changed();
    }

    @Override
    public int affinity(VillageId one, VillageId other) {
        return one.equals(other) ? 0 : network().affinity(Link.between(one, other));
    }

    @Override
    public int mutualDefenseAffinity() {
        return settings.get().mutualDefenseAffinity();
    }

    @Override
    public void helped(VillageId lender, VillageId helped) {
        network().adjustAffinity(Link.between(lender, helped), 1, settings.get().maxAffinity());
        data.changed();
    }

    /** Paves up to {@link #COLUMNS_PER_PAVE} columns of one road, taking the roads in turn. */
    private void paveSome() {
        var planned = List.copyOf(network().roads().entrySet());
        if (planned.isEmpty()) {
            return;
        }
        var entry = planned.get(Math.floorMod(nextRoad++, planned.size()));
        List<RoadPoint> columns = entry.getValue().pavable(settings.get().plazaClearance());
        if (columns.isEmpty()) {
            return;
        }
        int from = paveCursor.getOrDefault(entry.getKey(), 0);
        for (int i = 0; i < Math.min(COLUMNS_PER_PAVE, columns.size()); i++) {
            roads.pave(columns.get((from + i) % columns.size()), () -> payBridge(entry.getKey()));
        }
        paveCursor.put(entry.getKey(), (from + COLUMNS_PER_PAVE) % columns.size());
    }

    /** One log from either village of the road pays a patch of bridge deck; false if neither has one. */
    private boolean payBridge(Link link) {
        for (var id : List.of(link.first(), link.second())) {
            var village = villages.find(id);
            if (village.isEmpty()) {
                continue;
            }
            var log = village.get().stockpile().snapshot().entrySet().stream()
                    .filter(stock -> stock.getValue() > 0 && groups.contains(LOGS, stock.getKey()))
                    .map(Map.Entry::getKey)
                    .findFirst();
            if (log.isPresent()) {
                village.get().stockpile().withdrawUpTo(log.get(), 1);
                villages.save(village.get());
                return true;
            }
        }
        return false;
    }
}
