package com.devscafe.citymustgrow.common.server;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.config.ServerConfig;
import com.devscafe.citymustgrow.common.actor.Personas;
import com.devscafe.citymustgrow.common.building.BuildingInspection;
import com.devscafe.citymustgrow.common.building.LevelGrowth;
import com.devscafe.citymustgrow.common.building.LevelItemGroups;
import com.devscafe.citymustgrow.common.building.TemplateBlueprints;
import com.devscafe.citymustgrow.common.building.ChestHome;
import com.devscafe.citymustgrow.common.building.TownHall;
import com.devscafe.citymustgrow.common.building.VillageSquare;
import com.devscafe.citymustgrow.common.care.LevelCare;
import com.devscafe.citymustgrow.common.census.LevelCensus;
import com.devscafe.citymustgrow.common.building.LevelFastGrowth;
import com.devscafe.citymustgrow.common.building.LevelRepairs;
import com.devscafe.citymustgrow.common.building.WorksSavedData;
import com.devscafe.citymustgrow.core.building.Look;
import com.devscafe.citymustgrow.common.colony.CartographerTraining;
import com.devscafe.citymustgrow.common.colony.LevelCartographers;
import com.devscafe.citymustgrow.common.craft.LevelCrafting;
import com.devscafe.citymustgrow.common.colony.LevelSiteGround;
import com.devscafe.citymustgrow.common.colony.LevelSiteProbe;
import com.devscafe.citymustgrow.common.connection.ClientPayloads;
import com.devscafe.citymustgrow.common.content.ContentHolder;
import com.devscafe.citymustgrow.common.defense.LevelDefense;
import com.devscafe.citymustgrow.common.info.VillageInfo;
import com.devscafe.citymustgrow.common.info.VillageNews;
import com.devscafe.citymustgrow.common.network.NetworkRuntime;
import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.devscafe.citymustgrow.common.planning.LevelTerrain;
import com.devscafe.citymustgrow.common.storehouse.LevelStorehouse;
import com.devscafe.citymustgrow.common.trade.LevelMerchants;
import com.devscafe.citymustgrow.common.work.PhysicalWork;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.app.ColonyMaterializer;
import com.devscafe.citymustgrow.core.app.ColonyService;
import com.devscafe.citymustgrow.core.app.ConstructionService;
import com.devscafe.citymustgrow.core.app.ConstructionWatch;
import com.devscafe.citymustgrow.core.app.Switches;
import com.devscafe.citymustgrow.core.app.Kingdoms;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.app.LotPlanning;
import com.devscafe.citymustgrow.core.app.MarketDemand;
import com.devscafe.citymustgrow.core.app.SettlementDetector;
import com.devscafe.citymustgrow.core.app.SimulationService;
import com.devscafe.citymustgrow.core.app.StorehouseKeeper;
import com.devscafe.citymustgrow.core.app.VillageFounder;
import com.devscafe.citymustgrow.core.app.VillageGrowth;
import com.devscafe.citymustgrow.core.app.VillageProgress;
import com.devscafe.citymustgrow.core.economy.MaterialKey;
import com.devscafe.citymustgrow.core.naming.VillageNamer;
import com.devscafe.citymustgrow.core.planning.LotPlanner;
import com.devscafe.citymustgrow.core.port.GameClock;
import com.devscafe.citymustgrow.core.village.Construction;
import com.devscafe.citymustgrow.core.village.Land;
import com.devscafe.citymustgrow.common.building.LevelConstruction;
import com.devscafe.citymustgrow.core.building.BuildOrder;
import com.devscafe.citymustgrow.core.building.ConstructionWorld;
import com.devscafe.citymustgrow.core.building.Orientation;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Plots;
import com.devscafe.citymustgrow.core.village.Storage;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import com.devscafe.citymustgrow.protocol.BuildZones;
import com.devscafe.citymustgrow.protocol.VillageStatus;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/** The villages of one dimension and the use cases that act on them. */
public final class DimensionRuntime {

    private final ServerLevel level;
    private final VillagesSavedData villages;
    private final VillageFounder founder;
    private final SimulationService simulation;
    private final SettlementDetector detector;
    private final PhysicalWork physicalWork;
    private final StorehouseKeeper storehouses;
    private final LotPlanning lotPlanning;
    private final LevelTerrain terrain;
    private final TemplateBlueprints blueprints;
    private final ContentHolder content;
    private final LevelGrowth growth;
    private final LevelDefense defense;
    private final NetworkRuntime network;
    private final LevelMerchants merchants;
    private final LevelCare care;
    private final LevelCensus census;
    /** Colonization decisions: only the overworld looks for colony sites (R2.26). */
    private final ColonyService colony;
    private final ColonyMaterializer colonies;
    private final LevelCrafting crafting;
    /** Debug fast growth, off unless turned on by command. */
    private final LevelFastGrowth fastGrowth;
    /** Puts back what attacks take from the village's buildings (R3.12). */
    private final LevelRepairs repairs;
    private final CartographerTraining training;
    /** A village's first days: no monster lingers on its land (decision geracao-de-vilas §10). */
    private final com.devscafe.citymustgrow.common.defense.FoundingTruce truce;
    /** Last HUD status sent to each player in this dimension. */
    private final Map<UUID, VillageStatus> statusSent = new HashMap<>();
    /** When each village last looked over its square ({@link VillageSquare}); not saved: a look costs nothing. */
    private final Map<com.devscafe.citymustgrow.core.village.VillageId, Long> squaresLookedAt = new HashMap<>();
    private boolean furnishingSquares = true;
    /** Players showing build zones, and what they were last sent. */
    private final Map<UUID, BuildZones> zonesSent = new HashMap<>();

    private DimensionRuntime(ServerLevel level, VillagesSavedData villages, VillageFounder founder,
                             SimulationService simulation, SettlementDetector detector, PhysicalWork physicalWork,
                             StorehouseKeeper storehouses, TemplateBlueprints blueprints, ContentHolder content,
                             LevelGrowth growth, NetworkRuntime network, LevelDefense defense, LevelMerchants merchants,
                             ColonyService colony, ColonyMaterializer colonies, LevelCrafting crafting,
                             LevelFastGrowth fastGrowth, LevelRepairs repairs,
                             com.devscafe.citymustgrow.common.defense.FoundingTruce truce) {
        this.level = level;
        this.truce = truce;
        this.villages = villages;
        this.founder = founder;
        this.simulation = simulation;
        this.detector = detector;
        this.physicalWork = physicalWork;
        this.storehouses = storehouses;
        this.lotPlanning = new LotPlanning(villages, com.devscafe.citymustgrow.common.building.VillageAvenues.planner(level));
        this.terrain = new LevelTerrain(level);
        this.blueprints = blueprints;
        this.content = content;
        this.growth = growth;
        this.defense = defense;
        this.network = network;
        this.merchants = merchants;
        this.care = new LevelCare(level, villages, defense::calm);
        this.census = new LevelCensus(level, villages);
        this.colony = colony;
        this.colonies = colonies;
        this.crafting = crafting;
        this.fastGrowth = fastGrowth;
        this.repairs = repairs;
        this.training = new CartographerTraining(level, villages);
        growth.knowing(village -> VillageProgress.seen(Map.of(
                VillageProgress.GUARDS, () -> defense.hiredGuards(village.id()).size(),
                VillageProgress.WALL_CLOSED, () -> physicalWork.wallClosed(village) ? 1 : 0,
                VillageProgress.DARK_SPOTS, () -> defense.darkSpots(village),
                VillageProgress.LAMPS, () -> defense.lamps(village),
                VillageProgress.UNCONNECTED, () -> growth.unconnected(village),
                VillageProgress.BRIDGES_MISSING, () -> physicalWork.bridgesMissing(village),
                VillageProgress.STREETS_MISSING, () -> physicalWork.streetsMissing(village),
                VillageProgress.COLONIES, () -> network.network().colonies().coloniesOf(village.id()).size(),
                VillageProgress.ROUTES, () -> network.network().linked(village.id()).size(),
                VillageProgress.ALLIES, () -> network.network().allies(village.id()).size())));
        growth.openingStreets(physicalWork::inTheStreetsWay);
        growth.afterLooking(this::crown);
        // Lamps, the wall, bridges and more guards are answers of the village's needs: each system
        // does its work only while a need that presses asks for it.
        defense.orderedBy(growth::ordered);
        physicalWork.orderedBy(growth::ordered);
    }

    static DimensionRuntime create(ServerLevel level, ContentHolder content, Supplier<ServerConfig> config,
                                   java.util.function.IntSupplier serverWorks,
                                   VillageNamer namer, Personas personas) {
        VillagesSavedData villages = level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE);
        GameClock clock = level::getGameTime;
        long seed = level.getSeed();
        long dimensionSalt = level.dimension().identifier().toString().hashCode();
        var storehouses = new StorehouseKeeper(villages, new LevelStorehouse(level));
        var blueprints = new TemplateBlueprints(level.getServer());
        var works = level.getDataStorage().computeIfAbsent(WorksSavedData.TYPE);
        var repairsLater = new java.util.concurrent.atomic.AtomicReference<LevelRepairs>();
        var growthLater = new java.util.concurrent.atomic.AtomicReference<LevelGrowth>();
        var workLater = new java.util.concurrent.atomic.AtomicReference<PhysicalWork>();
        Consumer<Village> finishBuilding = village -> {
            // What the village set in the buildings the work took down goes with them (playtest 2026-12-20).
            village.construction().ifPresent(work -> com.devscafe.citymustgrow.common.building.Fittings.afterWork(level, village,
                    work, blueprints));
            var demolition = village.construction().filter(Construction::demolition);
            if (demolition.isPresent()) {
                // The building is down: its ground is the village's street now, its material back in stock.
                var lot = demolition.get().lot();
                var back = blueprints.find(demolition.get().blueprint())
                        .map(found -> constructions(level, villages, content).demolished(village, found.blueprint()))
                        .orElse(Map.of());
                if (village.construction().isPresent()) {
                    village.plan().remove(lot);
                    village.finishConstruction();
                }
                village.life().chronicle().record(GameTime.day(village.simulatedUntil()), DEMOLISHED, 1);
                villages.save(village);
                works.forget(village.id(), lot);
                int trodden = java.util.Optional.ofNullable(workLater.get()).map(work -> work.openStreetOver(village, lot)).orElse(0);
                CityMustGrow.LOG.info("{} took down its {} at {}: {} back in stock, {} blocks of street trodden", village.name(),
                        lot.building(), lot.origin(), back, trodden);
                VillageNews.demolished(level, village, lot.building());
                return;
            }
            if (village.construction().filter(Construction::repair).isPresent()) {
                // A repair (R3.12): the building was there all along; only the work is done.
                constructions(level, villages, content).finish(village);
                return;
            }
            var building = village.construction().map(construction -> construction.lot().building());
            village.construction().ifPresent(construction -> works.finished(village.id(), construction.lot(),
                    construction.blueprint(), construction.rotation()));
            // Its footpath starts at its front; it is laid below, once the building stands, if a need asks.
            village.construction().ifPresent(construction -> blueprints.find(construction.blueprint())
                    .map(found -> found.blueprint().front().rotated(construction.rotation()))
                    .ifPresent(front -> java.util.Optional.ofNullable(growthLater.get())
                            .ifPresent(growth -> growth.faces(construction.lot(), front))));
            village.construction().map(Construction::lot)
                    .filter(lot -> VillageLevel.isTownHall(lot.building()))
                    .ifPresent(hall -> {
                        TownHall.moveBellInto(level, village, hall);
                        TownHall.furnish(level, village, hall);
                        TownHall.openGates(level, hall);
                    });
            village.construction().map(Construction::lot)
                    .filter(lot -> lot.building().equals(Storage.STOREHOUSE))
                    .filter(lot -> ChestHome.storehouse(village).isEmpty())
                    .flatMap(storehouse -> ChestHome.moveInto(level, village, storehouse))
                    .ifPresent(moved -> VillageNews.storehouseMoved(level, village));
            // R2.8: the builder looks the building over; missing blocks go to the repairs.
            var report = village.construction().flatMap(construction -> blueprints.find(construction.blueprint())
                    .map(found -> BuildingInspection.inspect(level, found, construction.lot(), construction.rotation())));
            report.ifPresent(found -> {
                if (!found.sound()) {
                    CityMustGrow.LOG.warn("{} finished a {} with problems: {}", village.name(),
                            building.map(Object::toString).orElse("building"), found.problems());
                }
                if (found.missingBlocks()) {
                    java.util.Optional.ofNullable(repairsLater.get()).ifPresent(repairs -> repairs.lookNow(village.id()));
                }
            });
            // R2.13: the town hall flies the village's banner by its door.
            village.construction().map(Construction::lot)
                    .filter(lot -> VillageLevel.isTownHall(lot.building()))
                    .ifPresent(hall -> report.flatMap(BuildingInspection.Report::door).ifPresent(door ->
                            BuildingInspection.hangBanner(level, door, hall, Look.colourOf(village))));
            constructions(level, villages, content).finish(village);
            java.util.Optional.ofNullable(growthLater.get()).ifPresent(growth -> growth.layWays(village));
            building.ifPresent(built -> VillageNews.finished(level, village, built));
        };
        var cartographers = new LevelCartographers(level);
        var growth = remember(growthLater, new LevelGrowth(level, villages, blueprints, content::content,
                com.devscafe.citymustgrow.common.building.VillageAvenues.planner(level)))
                .onItsLand()
                .planningBy(village -> config.get().cartographerRequired() ? cartographers.levelOf(village)
                        : VillageGrowth.ANY_LEVEL.applyAsInt(village))
                .decidedBy(village -> config.get().cartographerRequired() ? cartographers.librarianLevelOf(village)
                        : VillageGrowth.ANY_LEVEL.applyAsInt(village))
                .declining(() -> config.get().decline())
                .governedBy(level.getDataStorage().computeIfAbsent(com.devscafe.citymustgrow.common.cartography.HandOrdersSavedData.TYPE));
        var groups = new LevelItemGroups();
        var network = NetworkRuntime.create(level, villages, content, storehouses::keep,
                (village, material) -> MarketDemand.forBuildings(growth.materialsWanted(village.id()), material, groups),
                personas);
        var defense = new LevelDefense(level, villages, content::content, personas, network)
                .mannedOn(village -> java.util.Optional.ofNullable(workLater.get()).map(work -> work.wallWalk(village))
                        .orElse(com.devscafe.citymustgrow.common.defense.WallWalk.NONE))
                .gatedBy(village -> java.util.Optional.ofNullable(workLater.get()).map(work -> work.gatesOf(village))
                        .orElse(java.util.List.of()));
        growth.limitedBy(village -> {
            var land = growth.lands().of(village);
            return defense.calmFor(village, position -> land.contains(position.x(), position.z()));
        }, serverWorks, () -> config.get().maxConcurrentWorks());
        var dimensionName = level.dimension().identifier().toString();
        var colony = level.dimension() == Level.OVERWORLD
                ? new ColonyService(villages, network.store(), clock, () -> config.get().colonization(),
                        () -> content.content().economy(), new LevelSiteProbe(level), cartographers::levelOf,
                        village -> config.get().switches().enabled(Switches.System.NETWORK, dimensionName, village.id())
                                && config.get().switches().enabled(Switches.System.COLONIZATION, dimensionName, village.id()),
                        seed, () -> content.content().network(), namer)
                        .awayFrom(() -> java.util.Optional.of(level.getRespawnData().pos())
                                .map(spawn -> new com.devscafe.citymustgrow.core.village.Position(spawn.getX(), spawn.getY(), spawn.getZ())))
                : null;
        var materializer = level.dimension() == Level.OVERWORLD
                ? new ColonyMaterializer(villages, network.store(), clock, () -> config.get().colonization(),
                        new LevelSiteGround(level)).withNetwork(() -> content.content().network())
                : null;
        var runtime = new DimensionRuntime(level, villages,
                new VillageFounder(villages, clock, seed),
                new SimulationService(villages, clock, content::simulator, storehouses::keep)
                        .skipping(village -> config.get().switches().enabled(Switches.System.ECONOMY,
                                level.dimension().identifier().toString(), village.id()))
                        .dissolving(() -> config.get().lifecycle()),
                new SettlementDetector(villages, clock, namer, seed, dimensionSalt, () -> content.content().founding())
                        .withRules(() -> config.get().detection())
                        .mergingWithin(() -> config.get().mergeWithinBlocks()),
                remember(workLater, new PhysicalWork(level, villages, blueprints, finishBuilding, defense::isOffDuty, personas,
                        java.util.Optional.of(() -> content.content().materials()))
                        .shelteringWhen(village -> defense.underAttack(village.id()))
                        .guardedBy(defense::guardCap)),
                storehouses, blueprints, content, growth, network, defense, new LevelMerchants(level, villages),
                colony, materializer,
                new LevelCrafting(level, () -> content.content().crafts(), content.crafting(),
                        (village, material) -> MarketDemand.forBuildings(growth.materialsWanted(village.id()), material, groups)),
                new LevelFastGrowth(level, villages, growth, content::content, personas),
                remember(repairsLater, new LevelRepairs(level, villages, blueprints, () -> constructions(level, villages, content),
                        defense::underAttack)),
                new com.devscafe.citymustgrow.common.defense.FoundingTruce(level, villages, growth.lands()::of,
                        () -> config.get().boom()));
        runtime.mapShowsPlayers = () -> config.get().mapShowsPlayers();
        runtime.orders = com.devscafe.citymustgrow.common.order.LevelOrders.create(level, villages, growth, network, content,
                () -> config.get().orders(), personas);
        return runtime;
    }

    private static <T> T remember(java.util.concurrent.atomic.AtomicReference<T> holder, T value) {
        holder.set(value);
        return value;
    }

    /** Built on demand so reloaded material costs take effect at once. */
    private static ConstructionService constructions(ServerLevel level, VillagesSavedData villages, ContentHolder content) {
        return new ConstructionService(villages, com.devscafe.citymustgrow.common.building.VillageAvenues.planner(level),
                content.content().materials(), new LevelItemGroups());
    }

    public ServerLevel level() {
        return level;
    }

    public VillagesSavedData villages() {
        return villages;
    }

    public VillageFounder founder() {
        return founder;
    }

    public LevelGrowth growth() {
        return growth;
    }

    public LevelRepairs repairs() {
        return repairs;
    }

    /** Cartographers trained with paper from the stock (R2.22). */
    public CartographerTraining training() {
        return training;
    }

    /** Debug fast growth in this dimension. */
    public LevelFastGrowth fastGrowth() {
        return fastGrowth;
    }

    public LevelCare care() {
        return care;
    }

    /** The villages' people and their villagers in the world, kept in step. */
    public LevelCensus census() {
        return census;
    }

    public PhysicalWork physicalWork() {
        return physicalWork;
    }

    /** The census panel of {@code village}, asked from {@code anchor}. */
    public com.devscafe.citymustgrow.protocol.CensusPanel census(Village village, com.devscafe.citymustgrow.protocol.MarketOffer.Anchor anchor) {
        return com.devscafe.citymustgrow.common.census.CensusPanels.of(level, village,
                com.devscafe.citymustgrow.core.rules.VillageMetrics.foodDays(village, content.content().economy().diet()), anchor,
                defense.personas());
    }

    public LevelDefense defense() {
        return defense;
    }

    /** The truce of the villages' first days. */
    public com.devscafe.citymustgrow.common.defense.FoundingTruce truce() {
        return truce;
    }

    private com.devscafe.citymustgrow.common.map.KingdomMapFeed mapFeed;
    /** Whether the kingdom's map shows the other players (server config {@code map.show_players}). */
    private java.util.function.BooleanSupplier mapShowsPlayers = () -> true;

    /** What the kingdom's maps carried in this dimension are told. */
    com.devscafe.citymustgrow.common.map.KingdomMapFeed mapFeed() {
        if (mapFeed == null) {
            mapFeed = new com.devscafe.citymustgrow.common.map.KingdomMapFeed(level, villages(),
                    () -> Optional.ofNullable(network).map(NetworkRuntime::network)).showingPlayers(mapShowsPlayers);
        }
        return mapFeed;
    }

    private com.devscafe.citymustgrow.common.order.LevelOrders orders;

    /** What this dimension's villages order from travelling merchants (decision village-progression §15). */
    public com.devscafe.citymustgrow.common.order.LevelOrders orders() {
        return orders;
    }

    /** Relations, caravans and roads between the villages of this dimension. */
    public NetworkRuntime network() {
        return network;
    }

    /** The village whose center is closest to {@code pos}, within {@code maxDistance} blocks. */
    /** A board this close to a village's center serves it even off its drawn land. */
    static final int BOARD_REACH = 32;

    public Optional<Village> nearestVillage(BlockPos pos, int maxDistance) {
        var here = SettlementScanner.position(pos);
        return villages.all().stream()
                .filter(village -> village.site().center().horizontalDistanceSquared(here) <= (long) maxDistance * maxDistance)
                .min(Comparator.comparingLong(village -> village.site().center().horizontalDistanceSquared(here)));
    }

    /**
     * The village the player at {@code pos} stands in: the one whose land they are on, which
     * follows the village's shape ({@link Land}).
     */
    public Optional<Village> villageAt(BlockPos pos) {
        return growth.lands().at(pos);
    }

    /** Reserves a lot of the given size in the village's plan, if the land around allows it. */
    public Optional<Lot> reserveLot(Village village, ResourceId building, int width, int depth) {
        return lotPlanning.reserve(village, building, width, depth, terrain);
    }

    /** Starts building a structure template in the village, if it can afford it and has room. */
    public Optional<ConstructionService.Outcome> startConstruction(Village village, ResourceId blueprintId) {
        return blueprints.find(blueprintId)
                .map(loaded -> constructions(level, villages, content).start(village, loaded.blueprint(), terrain));
    }

    /** {@code blueprintId} as the village dresses what it builds: its landscape's style, its colour. */
    public ResourceId dressed(ResourceId blueprintId, Village village) {
        return blueprints.styles().dress(blueprintId, village);
    }

    /**
     * Starts building a blueprint in the village as a building of kind {@code building} (a generated
     * house has an id of its own, but its lot is a house's).
     */
    public Optional<ConstructionService.Outcome> startConstruction(Village village, ResourceId building,
                                                                   ResourceId blueprintId) {
        return blueprints.find(blueprintId)
                .map(loaded -> constructions(level, villages, content).start(village, building, loaded.blueprint(), terrain));
    }

    /**
     * Debug: raises a blueprint whole, at once and for nothing, unturned, the north-west corner of
     * its ground layer at {@code origin}. It goes in as a builder would put it (nothing anyone built
     * is replaced). Returns how many blocks changed; empty if there is no such blueprint.
     */
    public OptionalInt raise(ResourceId blueprintId, BlockPos origin) {
        var loaded = blueprints.find(blueprintId);
        if (loaded.isEmpty()) {
            return OptionalInt.empty();
        }
        var blueprint = loaded.get().blueprint();
        var lot = new Lot(blueprintId, SettlementScanner.position(origin), blueprint.width(), blueprint.depth());
        var world = new LevelConstruction(level, blueprints);
        int changed = 0;
        for (var step : BuildOrder.steps(blueprint)) {
            if (world.place(Orientation.place(lot, blueprint, 0, step), blueprint, step, 0) == ConstructionWorld.Result.PLACED) {
                changed++;
            }
        }
        return OptionalInt.of(changed);
    }

    /** Chronicle key: the village took a building down to open its main street. */
    public static final String DEMOLISHED = "demolished";

    /**
     * A village that rose to a capital is crowned the capital of its line, if the line has none
     * ({@link Kingdoms#crown}): its players hear it, and so do those of the other villages of the
     * new kingdom.
     */
    public void crown(Village village) {
        var book = network.network().colonies();
        Kingdoms.crown(village, villages, book).ifPresent(others -> {
            network.store().changed();
            CityMustGrow.LOG.info("{} is the capital of a kingdom of {} villages", village.name(), others.size() + 1);
            VillageNews.crowned(level, village, others.size() + 1);
            others.forEach(other -> VillageNews.joinedKingdom(level, other, village.name()));
        });
    }

    /** Works going in this dimension's villages now. */
    int worksUnderway() {
        return (int) villages.all().stream().filter(village -> village.construction().isPresent()).count();
    }

    /** How long a work may go without a single block before the village gives up on it: two days. */
    static final long STALLED_WORK_TICKS = 2 * GameTime.TICKS_PER_DAY;

    private final ConstructionWatch constructionWatch = new ConstructionWatch(STALLED_WORK_TICKS);

    /**
     * Scheduler job (R2.5): a work no builder has touched for {@link #STALLED_WORK_TICKS} (dead or
     * missing builders, an unreachable lot) is abandoned: the lot is freed and the unbuilt share
     * of the materials refunded, so the village can plan afresh.
     */
    void abandonStalledWorks() {
        long now = level.getGameTime();
        for (var village : villages.all()) {
            if (!constructionWatch.abandoned(village, now)) {
                continue;
            }
            var refund = abandonWork(village).orElse(Map.of());
            CityMustGrow.LOG.info("{} abandoned a stalled work; refunded {}", village.name(), refund);
        }
    }

    /**
     * The village gives up its work: the lot is freed and the unbuilt share of the materials
     * refunded. What was refunded; empty if it had no work.
     */
    public Optional<Map<ResourceId, Long>> abandonWork(Village village) {
        if (village.construction().isEmpty()) {
            return Optional.empty();
        }
        // An improvement given up stays as far as it got: the village keeps it as its work, to repair
        // and to improve again (it would otherwise know neither the old building nor the new).
        var given = village.construction().orElseThrow();
        if (!given.demolition() && (given.replaces().isPresent() || !given.absorbs().isEmpty())) {
            level.getDataStorage().computeIfAbsent(WorksSavedData.TYPE)
                    .finished(village.id(), given.lot(), given.blueprint(), given.rotation());
        }
        var refund = village.construction()
                .flatMap(construction -> blueprints.find(construction.blueprint()))
                .map(found -> constructions(level, villages, content).abandon(village, found.blueprint()))
                .orElse(Map.of());
        if (village.construction().isPresent()) {
            village.finishConstruction();
            villages.save(village);
        }
        constructionWatch.forget(village);
        return Optional.of(refund);
    }

    /**
     * Debug: the village takes down the building on {@code lot}, by the rules it takes one down by
     * itself (free beds for whoever lives there, nothing else under way); with
     * {@code whateverTheBeds}, even with no bed left for them. Empty if the village did not build
     * it: it does not know what it is made of.
     */
    public Optional<ConstructionService.Outcome> demolish(Village village, Lot lot, boolean whateverTheBeds) {
        var works = level.getDataStorage().computeIfAbsent(WorksSavedData.TYPE);
        var work = works.of(village.id()).stream().filter(known -> known.lot().equals(lot)).findFirst();
        var blueprint = work.flatMap(known -> blueprints.find(known.blueprint()));
        if (blueprint.isEmpty()) {
            return Optional.empty();
        }
        var outcome = constructions(level, villages, content).demolish(village, lot, blueprint.get().blueprint(),
                work.get().rotation(), whateverTheBeds);
        if (outcome == ConstructionService.Outcome.STARTED) {
            works.forget(village.id(), lot);
            VillageNews.demolishing(level, village, lot.building());
        }
        return Optional.of(outcome);
    }

    /** Debug: the village is forgotten, by the villages and by their network. Its blocks stay. */
    public void forget(Village village) {
        villages.remove(village.id());
        network.forget(village.id());
        orders.forget(village.id());
        constructionWatch.forget(village);
        level.getDataStorage().computeIfAbsent(com.devscafe.citymustgrow.common.building.BuildersTablesSavedData.TYPE)
                .forget(village.id());
    }

    /** What a blueprint costs in raw village resources, or empty if there is no such template. */
    public Optional<Map<MaterialKey, Long>> costOf(ResourceId blueprintId) {
        return blueprints.find(blueprintId).map(loaded -> content.content().materials().costOf(loaded.blueprint().bill()));
    }

    /** Percent of the building under construction done, if the village is building. */
    public OptionalInt constructionProgress(Village village) {
        return village.construction()
                .flatMap(construction -> blueprints.find(construction.blueprint()).map(found -> {
                    int total = construction.demolition() ? BuildOrder.demolition(found.blueprint()).size()
                            : found.blueprint().placements().size();
                    return total == 0 ? 100 : Math.min(100, construction.stepsDone() * 100 / total);
                }))
                .map(OptionalInt::of)
                .orElse(OptionalInt.empty());
    }

    /**
     * Scheduler job: tells every player of this dimension which village they stand in (the HUD),
     * when it changes, and once when they arrive in the dimension.
     */
    void broadcastStatus() {
        var present = new HashSet<UUID>();
        for (var player : level.players()) {
            present.add(player.getUUID());
            var status = villageAt(player.blockPosition())
                    .map(village -> VillageInfo.status(this, village))
                    .orElse(VillageStatus.OUTSIDE);
            var previous = statusSent.get(player.getUUID());
            if (!status.equals(previous)) {
                ClientPayloads.send(player, status);
                statusSent.put(player.getUUID(), status);
                if (status.inside() && (previous == null || !previous.name().equals(status.name()))) {
                    villageAt(player.blockPosition()).ifPresent(village -> VillageNews.welcome(player, village));
                }
            }
        }
        statusSent.keySet().retainAll(present);
        sendBuildZones();
        mapFeed().beat();
    }

    /** The player shows build zones (sent from the next status broadcast on) or hides them. */
    public void watchZones(UUID player, boolean on) {
        if (on) {
            zonesSent.putIfAbsent(player, null);
        } else {
            zonesSent.remove(player);
        }
    }

    /** Players showing build zones get the land of the village they stand in, when it changes. */
    private void sendBuildZones() {
        for (var player : level.players()) {
            if (!zonesSent.containsKey(player.getUUID())) {
                continue;
            }
            var zones = villageAt(player.blockPosition())
                    .map(this::buildZones)
                    .orElse(BuildZones.NONE);
            if (!zones.equals(zonesSent.get(player.getUUID()))) {
                ClientPayloads.send(player, zones);
                zonesSent.put(player.getUUID(), zones);
            }
        }
    }

    /** The village's land: the edge of where it may build ({@link Land}) and its lots, by state. */
    BuildZones buildZones(Village village) {
        var center = village.site().center();
        var underway = village.constructions().stream().map(Construction::lot).toList();
        var zones = village.plan().lots().stream()
                .map(lot -> new BuildZones.Zone(Plots.isPlot(lot) ? BuildZones.Kind.PLOT
                        : underway.contains(lot) ? BuildZones.Kind.UNDERWAY : BuildZones.Kind.BUILT,
                        lot.origin().x(), lot.origin().y(), lot.origin().z(), lot.width(), lot.depth()))
                .toList();
        var edge = growth.lands().of(village).edge().stream()
                .map(column -> new BuildZones.Edge(column.x(), column.z()))
                .toList();
        return new BuildZones(true, center.x(), center.y(), center.z(), edge, zones);
    }

    /** The book of {@code village}; {@code market}: the market can be asked for from where it was opened (a board). */
    public void sendBook(ServerPlayer player, Village village, boolean market) {
        ClientPayloads.send(player, VillageInfo.book(this, village, level.getGameTime()).withMarket(market));
    }

    /**
     * The village a board at {@code pos} serves: the one whose land it is on or, before the village's
     * land is drawn (a hamlet's first days), the one whose square it stands in.
     */
    public Optional<Village> boardVillage(BlockPos pos) {
        return villageAt(pos).or(() -> nearestVillage(pos, BOARD_REACH));
    }

    /** Scheduler job: every village with a built market has its merchant at the stall. */
    void keepMerchants() {
        merchants.keep();
    }

    /** Scheduler job: every village keeps its village chest standing. */
    void keepStorehouses() {
        var without = villages.all().stream().filter(village -> village.storehouse().isEmpty()).map(Village::id).toList();
        storehouses.keepAll();
        without.forEach(id -> villages.find(id)
                .filter(village -> village.storehouse().isPresent())
                .ifPresent(village -> VillageNews.storehouse(level, village)));
        long now = level.getGameTime();
        for (var village : villages.all()) {
            // The chest lives in the storehouse once there is one; the square has the lectern until the hall does.
            if (ChestHome.settle(level, village).isPresent()) {
                villages.save(village);
                VillageNews.storehouseMoved(level, village);
            }
            var center = village.site().center();
            Long looked = squaresLookedAt.get(village.id());
            if (furnishingSquares && (looked == null || now - looked >= SQUARE_PERIOD_TICKS)
                    && level.isPositionEntityTicking(new BlockPos(center.x(), center.y(), center.z()))) {
                squaresLookedAt.put(village.id(), now);
                VillageSquare.furnish(level, village);
            }
        }
        squaresLookedAt.keySet().removeIf(id -> villages.find(id).isEmpty());
    }

    /** A village looks over its square (the lectern and the cartography table) once a day, and when first seen. */
    static final long SQUARE_PERIOD_TICKS = 24_000;

    /**
     * Whether villages furnish their squares here (they do, unless told otherwise). Off for whoever
     * founds villages to watch something else, side by side: a lectern in one square gives a vanilla
     * trade to an unemployed villager up to 48 blocks away, in the village next door too.
     */
    public void furnishSquares(boolean on) {
        furnishingSquares = on;
    }

    /** Candidates a colony search judges per scheduler turn: each one reads the generator for dozens of columns. */
    static final int COLONY_CANDIDATES_PER_STEP = 2;

    /** Scheduler job (R2.24-R2.26): roots, contact, and the searches for colony sites. */
    void colonize() {
        if (colony != null) {
            colony.step(COLONY_CANDIDATES_PER_STEP);
            colonies.step();
        }
    }

    /** Scheduler job (R1.33, R1.34): what crafting needs to know of each village's craftsmen and needs. */
    void observeCrafting() {
        villages.all().forEach(crafting::observe);
    }

    /** Decisions of colonization in this dimension; null where it never runs (everything but the overworld). */
    public ColonyService colony() {
        return colony;
    }

    void advanceNextVillage() {
        simulation.advanceNext();
    }

    /** Scheduler job: look for new villages around the players of this dimension. */
    void detectAroundPlayers() {
        detectAround(level.players().stream().map(ServerPlayer::blockPosition).toList());
    }

    /**
     * R0.4: for every bell near {@code origin}, why it is (or is not) a village: one line each, with
     * the beds and free villagers counted and the reasons it fails, if any.
     */
    public List<String> explainSettlements(BlockPos origin) {
        var found = SettlementScanner.scan(level, List.of(origin));
        if (found.isEmpty()) {
            return List.of("no bell within " + SettlementScanner.SCAN_RADIUS + " blocks: a village needs a bell");
        }
        return found.stream().map(settlement -> {
            var why = detector.whyNot(settlement);
            return "bell at " + settlement.meetingPoint().x() + " " + settlement.meetingPoint().y() + " "
                    + settlement.meetingPoint().z() + ": " + settlement.homes() + " beds, "
                    + settlement.freeResidents() + "/" + settlement.residents() + " villagers free: "
                    + (why.isEmpty() ? "a village (or about to become one)" : String.join("; ", why));
        }).toList();
    }

    public List<Village> detectAround(Collection<BlockPos> origins) {
        return origins.isEmpty() ? List.of() : detector.detect(SettlementScanner.scan(level, origins));
    }
}
