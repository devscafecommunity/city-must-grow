package com.devscafe.citymustgrow.common.network;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.actor.Personas;
import com.devscafe.citymustgrow.common.building.LevelItemGroups;
import com.devscafe.citymustgrow.common.content.ContentHolder;
import com.devscafe.citymustgrow.common.defense.Allies;
import com.devscafe.citymustgrow.common.persistence.NetworkSavedData;
import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.devscafe.citymustgrow.core.app.NetworkService;
import com.devscafe.citymustgrow.core.app.RoadBridges;
import com.devscafe.citymustgrow.core.app.RoadDressings;
import com.devscafe.citymustgrow.core.app.RoadPlanning;
import com.devscafe.citymustgrow.core.kernel.Every;
import com.devscafe.citymustgrow.core.network.Link;
import com.devscafe.citymustgrow.core.network.NetworkSettings;
import com.devscafe.citymustgrow.core.network.Road;
import com.devscafe.citymustgrow.core.network.RoadGround;
import com.devscafe.citymustgrow.core.network.RoadPlanner;
import com.devscafe.citymustgrow.core.network.RoadPoint;
import com.devscafe.citymustgrow.core.network.VillageNetwork;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerLevel;

/**
 * The village network of one dimension wired to the world: trading days in lockstep with the
 * villages (abstract, runs whether or not anyone is near), road planning between friends (and
 * re-planning of roads first planned across unloaded land), paving of those roads where a player
 * is around, and caravans walked for real along them when both villages are loaded. One scheduler
 * job, {@link #step()}, drives it all.
 *
 * <p>A road is dressed as the poorer of its two villages can afford ({@link RoadDressings}): a
 * track between hamlets, cobbles between towns, an avenue between cities, in the palette of that
 * village's landscape and level. Where it meets a river no wider than the planner bridges, a
 * bridge of that village's grade spans it ({@link RoadBridges}). It is laid a chunk or two at a time
 * where a player is near, each block paid from the poorer village's stock, then the other's; the
 * lots of every village are left alone. Over water no bridge could span, it is still a plank deck
 * paid in logs.
 *
 * <p>Also the defense's view of the relations ({@link Allies}): friends lend each other guards,
 * and helping makes friends.
 */
public final class NetworkRuntime implements Allies {

    /** Roads are planned at most every 10 seconds, one per time. */
    private static final int PLAN_PERIOD_TICKS = 200;
    /** Roads are paved a stretch at a time, once a second. */
    private static final int PAVE_PERIOD_TICKS = 20;
    /** Chunks of a road's works looked at each time. */
    private static final int CHUNKS_PER_PAVE = 2;
    /** A road crossing land nobody has surveyed yet is dressed again this often. */
    private static final long RESURVEY_TICKS = 1_200;
    /** Caravans on the road are walked (or spawned) once a second. */
    private static final int WALK_PERIOD_TICKS = 20;
    private static final ResourceId LOGS = ResourceId.parse("minecraft:logs");
    /** How roads are planned, and so how much water one may cross: a bridge spans no more. */
    private static final RoadPlanner.Settings PLANNER = RoadPlanner.Settings.defaults();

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
    private final Map<Link, Dressing> dressings = new HashMap<>();
    /** The ground each road was first seen on, column by column: a road laid is dressed again on it, not on itself. */
    private final RoadSurveySavedData surveyed;
    private final ServerLevel level;
    private int nextRoad;

    /**
     * A road as last dressed: for that road, at the poorer village's level and landscape, when.
     * Its works (bridges included) come a chunk at a time; {@code water} are the columns of the
     * water no bridge spans, still left to a plank deck,
     * and {@code blind} says whether some column of it was not surveyed.
     */
    private record Dressing(Road road, int level, Landscape landscape, long at, RoadDressings.Dressed dressed,
                            List<List<RoadDressings.Work>> chunks, List<RoadPoint> water, boolean blind) {
    }

    private NetworkRuntime(ServerLevel level, NetworkSavedData data, NetworkService service, RoadPlanning planning,
                           Supplier<NetworkSettings> settings, VillagesSavedData villages, Personas personas) {
        this.level = level;
        this.surveyed = RoadSurveySavedData.of(level);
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
        var planning = new RoadPlanning(villages, data, new RoadPlanner(PLANNER), settings);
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

    /** Lays every work of the road between two villages where a player is near now; returns the blocks laid. */
    public int paveNow(Link link) {
        var road = network().road(link);
        var dressing = road.flatMap(found -> dressingOf(link, found));
        if (dressing.isEmpty()) {
            return 0;
        }
        var paid = new LinkedHashSet<Village>();
        int laid = dressing.get().chunks().stream().mapToInt(works -> lay(link, works, payer(link, paid))).sum()
                + dressing.get().water().stream().mapToInt(point -> roads.pave(point, () -> payBridge(link))).sum();
        paid.forEach(villages::save);
        return laid;
    }

    /** The road between two villages as it is dressed now, if both (or one) of them are still there. */
    public Optional<RoadDressings.Dressed> dressing(Link link) {
        return network().road(link).flatMap(road -> dressingOf(link, road)).map(Dressing::dressed);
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

    /** Lays works of the road on {@code link}, remembering what it laid: its own blocks may give way when it is dressed again. */
    private int lay(Link link, List<RoadDressings.Work> works, java.util.function.Predicate<com.devscafe.citymustgrow.api.ResourceId> pay) {
        return roads.lay(works, pay, at -> surveyed.laid(link, at.asLong()), at -> surveyed.layDown(link, at.asLong()));
    }

    /** Lays {@link #CHUNKS_PER_PAVE} chunks of one road's works, taking the roads (and their chunks) in turn. */
    private void paveSome() {
        var planned = List.copyOf(network().roads().entrySet());
        if (planned.isEmpty()) {
            return;
        }
        var entry = planned.get(Math.floorMod(nextRoad++, planned.size()));
        var link = entry.getKey();
        var dressing = dressingOf(link, entry.getValue());
        if (dressing.isEmpty()) {
            return;
        }
        var paid = new LinkedHashSet<Village>();
        var chunks = dressing.get().chunks();
        if (!chunks.isEmpty()) {
            int from = paveCursor.getOrDefault(link, 0);
            for (int i = 0; i < Math.min(CHUNKS_PER_PAVE, chunks.size()); i++) {
                lay(link, chunks.get(Math.floorMod(from + i, chunks.size())), payer(link, paid));
            }
            paveCursor.put(link, Math.floorMod(from + CHUNKS_PER_PAVE, chunks.size()));
        }
        dressing.get().water().forEach(point -> roads.pave(point, () -> payBridge(link)));
        paid.forEach(villages::save);
    }

    /**
     * The road dressed for the poorer of its villages: again when the road was planned anew, when
     * that village rose or its landscape changed, and now and then while some of the road was not
     * surveyed. Empty once neither village is there.
     */
    private Optional<Dressing> dressingOf(Link link, Road road) {
        var poorer = List.of(link.first(), link.second()).stream().map(villages::find).flatMap(Optional::stream)
                .min(Comparator.comparingInt(Village::level).thenComparing(Village::id));
        if (poorer.isEmpty()) {
            return Optional.empty();
        }
        int villageLevel = poorer.get().level();
        var landscape = poorer.get().site().landscape();
        long now = level.getGameTime();
        var last = dressings.get(link);
        boolean stale = last == null || !last.road().equals(road) || last.level() != villageLevel || last.landscape() != landscape
                || last.blind() && (now - last.at() >= RESURVEY_TICKS || now < last.at());
        if (!stale) {
            return Optional.of(last);
        }
        var ground = roads.survey(surveyed::laidByAny);
        var blind = new boolean[1];
        RoadGround remembered = (x, z) -> {
            var point = new RoadPoint(x, z);
            var known = surveyed.cell(link, point);
            if (known.isPresent()) {
                return known.get();
            }
            var cell = ground.cell(x, z);
            if (cell.ground().known()) {
                surveyed.remember(link, point, cell);
            } else {
                blind[0] = true;
            }
            return cell;
        };
        List<Lot> lots = villages.all().stream().flatMap(village -> village.plan().lots().stream()).toList();
        RoadDressings.Allowed allowed = (x, z) -> lots.stream()
                .noneMatch(lot -> x >= lot.origin().x() && x <= lot.maxX() && z >= lot.origin().z() && z <= lot.maxZ());
        var unbridged = RoadDressings.road(road, settings.get().plazaClearance(), villageLevel, landscape, remembered, allowed);
        var bridged = RoadBridges.bridged(unbridged, villageLevel, landscape, RoadDressings.seed(road), PLANNER.maxBridge(), remembered,
                roads.bed(), allowed);
        var dressed = bridged.dressed();
        var byChunk = new TreeMap<Long, List<RoadDressings.Work>>();
        dressed.works().forEach(work -> byChunk.computeIfAbsent(((long) (work.x() >> 4) << 32) | ((work.z() >> 4) & 0xFFFFFFFFL),
                chunk -> new ArrayList<>()).add(work));
        var water = dressed.water().stream().flatMap(river -> river.columns().stream())
                .map(column -> new RoadPoint(column.x(), column.z())).toList();
        var dressing = new Dressing(road, villageLevel, landscape, now, dressed, List.copyOf(byChunk.values()), water, blind[0]);
        dressings.put(link, dressing);
        return Optional.of(dressing);
    }

    /** Pays a block of the road from the poorer village's stock, else the other's; the villages that paid go in {@code paid}. */
    private Predicate<ResourceId> payer(Link link, LinkedHashSet<Village> paid) {
        return item -> {
            var both = List.of(link.first(), link.second()).stream().map(villages::find).flatMap(Optional::stream)
                    .sorted(Comparator.comparingInt(Village::level).thenComparing(Village::id)).toList();
            for (var village : both) {
                if (RoadDressings.pay(item, List.of(village.stockpile()))) {
                    paid.add(village);
                    return true;
                }
            }
            return false;
        };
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
