package com.devscafe.citymustgrow.common.building;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.content.WorldContent;
import com.devscafe.citymustgrow.common.info.VillageNews;
import com.devscafe.citymustgrow.common.planning.LevelTerrain;
import com.devscafe.citymustgrow.common.planning.RememberedTerrain;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.common.world.VillageLands;
import com.devscafe.citymustgrow.core.app.ConstructionService.Outcome;
import com.devscafe.citymustgrow.core.app.ConstructionService;
import com.devscafe.citymustgrow.core.app.GrowthCouncil;
import com.devscafe.citymustgrow.core.app.GrowthNeeds;
import com.devscafe.citymustgrow.core.app.GrowthProgram;
import com.devscafe.citymustgrow.core.app.LotPlanning;
import com.devscafe.citymustgrow.core.app.VillageGrowth;
import com.devscafe.citymustgrow.core.app.VillageProgress;
import com.devscafe.citymustgrow.core.building.Look;
import com.devscafe.citymustgrow.core.building.BuildingType;
import com.devscafe.citymustgrow.core.economy.MaterialKey;
import com.devscafe.citymustgrow.core.economy.Payment;
import com.devscafe.citymustgrow.core.building.Facing;
import com.devscafe.citymustgrow.core.planning.LotPlanner;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.rules.LevelRule;
import com.devscafe.citymustgrow.core.rules.Metrics;
import com.devscafe.citymustgrow.core.rules.VillageWork;
import com.devscafe.citymustgrow.core.village.Condition;
import com.devscafe.citymustgrow.core.village.Construction;
import com.devscafe.citymustgrow.core.village.Decline;
import com.devscafe.citymustgrow.core.village.Land;
import com.devscafe.citymustgrow.core.structure.Structures;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Plots;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.profiling.Profiler;

/**
 * Villages near a player decide on their own what to build. Their beds are recounted from the
 * world's home POIs first (villages founded without a bell, and every finished house, change
 * them), then, at most once a day ({@link GrowthCouncil}), the answer to its most pressing need
 * is started from a vanilla template: needs ranked by pressure and cost, sticking to the building it
 * was saving for ({@link GrowthNeeds}, R2.12), and dressed in the village's style and colour
 * ({@link VillageStyles}, R2.13). A decision that takes longer than {@link #BUDGET_NANOS} is logged
 * (R2.15); it shows in the profiler as {@code citymustgrow_growth}.
 *
 * <p>Every look also lets the village rise to the level it has earned ({@link #advance}): a level
 * opens buildings to it, and its players hear of it.
 */
public final class LevelGrowth {

    /** How often active villages recount their beds and may hold their daily council. */
    public static final long CHECK_PERIOD_TICKS = 1_200;
    /** A found village has its town hall plot within about a second. */
    public static final long PLOT_PERIOD_TICKS = 20;
    private static final long PLOT_RETRY_TICKS = 1_200;
    /** What one decision may take (R2.15: measured at 2 to 8 ms on a busy village); above it, a warning. */
    public static final long BUDGET_NANOS = 8_000_000L;
    /**
     * A building that found no room is not looked for again this long, unless the village's lots
     * change first (third playtest: a village with no room searched its whole land every three
     * seconds, twice its budget each time).
     */
    static final long NO_ROOM_RETRY_TICKS = 1_200;

    /**
     * How long a village's answer about its works stands: whoever does a work asks before every
     * block, and the answer reads the whole wall.
     */
    static final long ORDERS_STAND_TICKS = 100;

    /** The works a village's needs ordered at {@code time}. */
    private record Orders(long time, Set<VillageWork> works) {
    }

    /** No room was found for a building while the village had these lots; looked for again at {@code retryAt}. */
    private record NoRoom(List<Lot> lots, long retryAt) {
    }

    private final ServerLevel level;
    private final VillageRepository villages;
    private final TemplateBlueprints blueprints;
    private final Supplier<WorldContent> content;
    private final LotPlanner planner;
    private final LevelTerrain terrain;
    private final VillageLands lands;
    /** The land each village looks for room on: round, of the planner's settings, unless {@link #onItsLand()}. */
    private java.util.function.Function<Village, Land> room;
    /** The templates each village found no room for, and when it looks again. */
    private final Map<VillageId, Map<ResourceId, NoRoom>> noRoom = new HashMap<>();
    private final GrowthCouncil council = new GrowthCouncil();
    private final Map<VillageId, List<VillageGrowth.Attempt>> lastDecision = new HashMap<>();
    /** The building each village is saving for (R2.12: it sticks to it unless something far more urgent comes up). */
    private final Map<VillageId, ResourceId> committed = new HashMap<>();
    /** Materials of the most urgent building each village could not afford at its last decision. */
    private final Map<VillageId, Map<MaterialKey, Long>> wanted = new HashMap<>();
    /** When a village that found no room for its town hall plot looks again. */
    private final Map<VillageId, Long> plotRetry = new HashMap<>();
    /** Villages whose houses were already looked at for a town hall since the server started. */
    private final Set<VillageId> houseLooked = new HashSet<>();
    /** The buildings of each village whose footpath was laid (or found impossible) this server run. */
    private final Map<VillageId, Set<Lot>> ways = new HashMap<>();
    /** Which way each building just finished faces, till its footpath is laid. */
    private final Map<Lot, Facing> fronts = new HashMap<>();
    /** The works that are no building each village does, as last asked of its needs. */
    private final Map<VillageId, Orders> orders = new HashMap<>();
    /** Time the decision under way has spent looking for room and starting works, for its report. */
    private long startingNanos;
    private final LevelFootpaths footpaths;
    /** What each village built and how: an improvement needs to know the building it replaces. */
    private final WorksSavedData works;
    private java.util.function.Predicate<Village> calm = village -> true;
    private java.util.function.IntSupplier worksUnderway = () -> 0;
    private java.util.function.IntSupplier mostWorks = () -> Integer.MAX_VALUE;
    private java.util.function.ToIntFunction<Village> cartographer = VillageGrowth.ANY_LEVEL;
    private java.util.function.ToIntFunction<Village> librarian = VillageGrowth.ANY_LEVEL;
    private java.util.function.Function<Village, Metrics> world = village -> VillageProgress.NOTHING_SEEN;
    /** How villages decline (the server config); off until whoever builds the growth says otherwise. */
    private Supplier<Decline> decline = () -> Decline.OFF;
    /** The building, of those handed in, that stands in the way of a village's main street; none if nobody looks. */
    private java.util.function.BiFunction<Village, List<Lot>, Optional<Lot>> inTheStreetsWay = (village, removable) -> Optional.empty();
    private java.util.function.Consumer<Village> looked = village -> { };
    /** When each village last looked for a building in its main street's way. */
    private final Map<VillageId, Long> streetLooked = new HashMap<>();

    public LevelGrowth(ServerLevel level, VillageRepository villages, TemplateBlueprints blueprints,
                       Supplier<WorldContent> content, LotPlanner planner) {
        this.level = level;
        this.villages = villages;
        this.blueprints = blueprints;
        this.content = content;
        this.planner = planner;
        this.terrain = new LevelTerrain(level);
        this.lands = new VillageLands(level, villages);
        this.room = village -> planner.heart(village.site().center());
        this.footpaths = new LevelFootpaths(level, planner.avenues());
        this.works = level.getDataStorage().computeIfAbsent(WorksSavedData.TYPE);
    }

    /** Each village's land: it follows the village's shape, not a circle round its bell. */
    public VillageLands lands() {
        return lands;
    }

    /**
     * Villages build anywhere on their land ({@link #lands}), so a village grows past the circle
     * round its bell, the way it is already going (third playtest: a village by a river filled its
     * circle and stopped, with open land beyond). Without this they keep to the round land of the
     * planner's settings.
     */
    public LevelGrowth onItsLand() {
        this.room = lands::of;
        return this;
    }

    /**
     * R2.11: a village starts no work while {@code calm} says no (alarm, raid, a threat about), nor
     * while the server already has {@code mostWorks} works going.
     */
    public LevelGrowth limitedBy(java.util.function.Predicate<Village> calm, java.util.function.IntSupplier worksUnderway,
                                 java.util.function.IntSupplier mostWorks) {
        this.calm = calm;
        this.worksUnderway = worksUnderway;
        this.mostWorks = mostWorks;
        return this;
    }

    /**
     * R2.21: works that require a cartographer wait for one of that level; {@code level} is the
     * village's cartographer level, or {@link VillageGrowth#ANY_LEVEL} when the config turns the rule off.
     */
    public LevelGrowth planningBy(java.util.function.ToIntFunction<Village> level) {
        this.cartographer = level;
        return this;
    }

    /**
     * RP.5: the village's librarian decides what it builds and whether it can pay (what it lacks
     * goes to the market, {@link #materialsWanted}); its cartographer chooses and checks the site.
     * Without either, nothing but the town hall starts (the hall comes with their workstations,
     * {@link TownHall#furnish}). {@code level} is the village's librarian level, or
     * {@link VillageGrowth#ANY_LEVEL} when the config turns the rule off.
     */
    public LevelGrowth decidedBy(java.util.function.ToIntFunction<Village> level) {
        this.librarian = level;
        return this;
    }

    /**
     * What only the world knows about a village, for the requirements of its levels and for its
     * needs: how many guards it has, whether its wall is closed, its dark spots
     * ({@link VillageProgress#seen}).
     */
    public LevelGrowth knowing(java.util.function.Function<Village, Metrics> world) {
        this.world = world;
        return this;
    }

    /** Villages seen short of their level for long enough fall one ({@link VillageProgress#decline}), as {@code rules} say. */
    public LevelGrowth declining(Supplier<Decline> rules) {
        this.decline = rules;
        return this;
    }

    /**
     * A city opens its main street: {@code inTheWay} says which of the houses handed in, if one
     * alone, stands in the street's way ({@link #openStreet}).
     */
    public LevelGrowth openingStreets(java.util.function.BiFunction<Village, List<Lot>, Optional<Lot>> inTheWay) {
        this.inTheStreetsWay = inTheWay;
        return this;
    }

    /** What each village's governor ordered with the Cartographer's Hand (decision mao-do-cartografo). */
    private com.devscafe.citymustgrow.core.cartography.OrderBook governed = com.devscafe.citymustgrow.core.cartography.OrderBook.NONE;

    /**
     * The villages' growth obeys their governors' orders kept in {@code book} (decision
     * mao-do-cartografo): what they ordered down comes down first, the pinned building is tried
     * first, the needs are weighed in their order, and no lot goes where their zones and roads say not.
     */
    public LevelGrowth governedBy(com.devscafe.citymustgrow.core.cartography.OrderBook book) {
        this.governed = book;
        return this;
    }

    /** The governors' orders this growth obeys. */
    public com.devscafe.citymustgrow.core.cartography.OrderBook governed() {
        return governed;
    }

    /** Whether the village built the building on {@code lot} itself (it knows its blueprint, so it can take it down). */
    public boolean knows(Village village, Lot lot) {
        return works.of(village.id()).stream().anyMatch(work -> work.lot().equals(lot));
    }

    /** {@code looked} is told of every active village each time the villages are looked at, once it rose as far as it earned. */
    public LevelGrowth afterLooking(java.util.function.Consumer<Village> looked) {
        this.looked = looked;
        return this;
    }

    /**
     * Scheduler job: every active village recounts its beds and rises if it earned its next level;
     * one whose daily council is due decides.
     */
    public void check() {
        var active = villages.all().stream().filter(this::isActive).toList();
        active.forEach(this::countHomes);
        active.forEach(this::advance);
        active.forEach(looked);
        active.forEach(this::layWays);
        var met = council.nextToMeet(active.stream().map(Village::id).toList(), level.getGameTime())
                .flatMap(id -> active.stream().filter(village -> village.id().equals(id)).findFirst());
        met.ifPresent(this::decide);
        // A village saving up does not wait for tomorrow's council: as soon as the stock affords
        // what it wanted (a player sold it the missing materials), it starts.
        active.stream()
                .filter(village -> met.filter(village::equals).isEmpty())
                .filter(village -> com.devscafe.citymustgrow.core.app.BuilderSlots.free(village) && waitingForMaterials(village))
                .forEach(this::decide);
    }

    /**
     * The works that are no building the village does now ({@link GrowthNeeds#ordered}): lamps, its
     * wall, more guards, footpaths, bridges, each while a need that presses asks for it. The answer
     * stands for {@link #ORDERS_STAND_TICKS}.
     */
    public Set<VillageWork> orders(Village village) {
        long now = level.getGameTime();
        var last = orders.get(village.id());
        if (last == null || now - last.time() >= ORDERS_STAND_TICKS || now < last.time()) {
            var loaded = content.get();
            last = new Orders(now, GrowthNeeds.ordered(village, loaded.progression(), loaded.economy().diet(),
                    world.apply(village)));
            orders.put(village.id(), last);
        }
        return last.works();
    }

    /** Whether a need of the village asks for {@code work} now ({@link #orders}). */
    public boolean ordered(Village village, VillageWork work) {
        return orders(village).contains(work);
    }

    /** Buildings of the village that stand and whose footpath has not been laid yet. */
    public int unconnected(Village village) {
        var laid = ways.getOrDefault(village.id(), Set.of());
        return (int) GrowthProgram.standing(village).filter(lot -> !laid.contains(lot)).count();
    }

    /** The building just finished on {@code lot} has its door on {@code front}: its footpath starts there. */
    public void faces(Lot lot, Facing front) {
        fronts.put(lot, front);
    }

    /** The ways this growth lays: along the avenues its planner keeps its lots off. */
    public LevelFootpaths footpaths() {
        return footpaths;
    }

    /**
     * Lays the footpaths of the village's buildings that have none yet, if a need asks for them
     * ({@link VillageWork#PATHS}): each joins the nearest way, so most are short. A building no way
     * can reach is not tried again this run. Returns the blocks laid.
     */
    public int layWays(Village village) {
        if (unconnected(village) == 0) {
            return 0;
        }
        orders.remove(village.id());
        if (!ordered(village, VillageWork.PATHS)) {
            return 0;
        }
        var laid = ways.computeIfAbsent(village.id(), fresh -> new HashSet<>());
        int blocks = GrowthProgram.standing(village).filter(lot -> !laid.contains(lot)).toList().stream()
                .mapToInt(lot -> {
                    laid.add(lot);
                    int paved = footpaths.connect(village, lot, Optional.ofNullable(fronts.remove(lot)));
                    noteNoWay(village, lot);
                    return paved;
                })
                .sum();
        laid.retainAll(village.plan().lots());
        orders.remove(village.id());
        if (blocks > 0) {
            CityMustGrow.LOG.info("{} lays {} blocks of footpath to its buildings", village.name(), blocks);
        }
        return blocks;
    }

    /**
     * R2.8: with its footpath laid, a building's door opens onto a way. One whose door still does
     * not (no way could be reached, or the ground before it is not ground a path is laid on) is told.
     */
    private void noteNoWay(Village village, Lot lot) {
        if (!level.isLoaded(new BlockPos(lot.origin().x(), lot.origin().y(), lot.origin().z()))
                || !level.isLoaded(new BlockPos(lot.maxX(), lot.origin().y(), lot.maxZ()))) {
            return;
        }
        works.of(village.id()).stream()
                .filter(work -> work.lot().equals(lot))
                .findFirst()
                .flatMap(work -> blueprints.find(work.blueprint())
                        .flatMap(loaded -> BuildingInspection.inspect(level, loaded, lot, work.rotation()).door()))
                .filter(door -> !BuildingInspection.opensOntoAWay(level, door, lot, village.site().center()))
                .ifPresent(door -> CityMustGrow.LOG.warn("{}: the door of its {} at {} opens onto no way, even with its"
                        + " footpath laid", village.name(), lot.building(), door.toShortString()));
    }

    private boolean waitingForMaterials(Village village) {
        return lastDecision(village.id()).stream().anyMatch(attempt -> attempt.outcome() == Outcome.CANNOT_AFFORD);
    }

    /**
     * Scheduler job: every active village without a town hall, under way or set aside, sets a plot
     * aside for it as close to its bell as the land allows ({@link LotPlanner}: dry, flat enough, free).
     * The hall is built there when the village decides to; the bell then moves in. A village with no
     * room tries again a minute later.
     */
    public void setAsideTownHalls() {
        long now = level.getGameTime();
        villages.all().stream()
                .filter(this::isActive)
                .filter(village -> plotRetry.getOrDefault(village.id(), Long.MIN_VALUE) <= now)
                .forEach(village -> {
                    if (adoptHouse(village)) {
                        return;
                    }
                    if (needsTownHallPlot(village) && setAsideTownHall(village).isEmpty()) {
                        plotRetry.put(village.id(), now + PLOT_RETRY_TICKS);
                    }
                });
    }

    /**
     * A generated village without a town hall (only a plot, or nothing) takes the hall it was born
     * with ({@link GeneratedHall}), or else makes its biggest house by the bell its hall, once per
     * server run ({@link NaturalTownHall}).
     */
    private boolean adoptHouse(Village village) {
        boolean hasHall = village.plan().lots().stream().anyMatch(lot -> VillageLevel.isTownHall(lot.building()));
        if (!houseLooked.add(village.id())) {
            return false;
        }
        if (hasHall) {
            // Halls built before RP.7, or whose workstations were taken, get them back once a run.
            TownHall.built(village).ifPresent(hall -> {
                if (TownHall.furnish(level, village, hall) > 0) {
                    CityMustGrow.LOG.info("{} furnishes its town hall with the workstations of its trades", village.name());
                }
                // A castle's gates shut again (by a player, or hung anew by a repair) are opened once a run.
                TownHall.openGates(level, hall);
            });
            var moved = NaturalTownHall.reconsider(level, village);
            moved.ifPresent(better -> {
                villages.save(village);
                CityMustGrow.LOG.info("{} moves its town hall to the house at {}", village.name(), better.origin());
            });
            if (moved.isEmpty() && TownHall.tidy(level, village)) {
                villages.save(village);
                CityMustGrow.LOG.info("{} tidies its bell and chest into a corner of the town hall", village.name());
            } else if (moved.isEmpty()) {
                TownHall.built(village).ifPresent(hall -> {
                    var center = village.site().center();
                    if (TownHall.moveChestBeside(level, village, hall, new BlockPos(center.x(), center.y(), center.z()))
                            .isPresent()) {
                        villages.save(village);
                    }
                });
            }
            return moved.isPresent();
        }
        var generated = GeneratedHall.adopt(level, village);
        if (generated.isPresent()) {
            var found = generated.get();
            works.finished(village.id(), found.lot(), found.blueprint(), found.rotation());
            faces(found.lot(), found.front());
            // What it grew into before it was found is its own work too (formula das vilas, step 3).
            found.grown().forEach(building -> works.finished(village.id(), building.lot(), building.blueprint(), building.rotation()));
            if (!found.grown().isEmpty()) {
                CityMustGrow.LOG.info("{} grew to level {} before it was found: {} buildings", village.name(), found.level(),
                        found.grown().size());
            }
            TownHall.furnish(level, village, found.lot());
            villages.save(village);
            CityMustGrow.LOG.info("{} was born with its town hall at {}", village.name(), found.lot().origin());
            return true;
        }
        var hall = NaturalTownHall.adopt(level, village);
        hall.ifPresent(adopted -> {
            TownHall.furnish(level, village, adopted);
            villages.save(village);
            CityMustGrow.LOG.info("{} makes its house at {} its town hall", village.name(), adopted.origin());
        });
        return hall.isPresent();
    }

    /**
     * A village born right now with {@code piece} as its hall (the Right to Rule, decision
     * direito-de-reinar): the hall is its own at once, as a generated village's is when it is found.
     */
    public void bornWith(Village village, com.devscafe.citymustgrow.common.worldgen.FoundingHallPiece piece) {
        var found = GeneratedHall.adopt(level, village, piece);
        works.finished(village.id(), found.lot(), found.blueprint(), found.rotation());
        faces(found.lot(), found.front());
        TownHall.furnish(level, village, found.lot());
        villages.save(village);
        CityMustGrow.LOG.info("{} was founded with its town hall at {}", village.name(), found.lot().origin());
    }

    private static boolean needsTownHallPlot(Village village) {
        var plot = Plots.of(TownHall.ID);
        return village.plan().lots().stream()
                .noneMatch(lot -> VillageLevel.isTownHall(lot.building()) || lot.building().equals(plot));
    }

    /**
     * Sets the town hall's plot aside: square, wide enough for any of the village's hall templates
     * and for the largest the generator draws it, and, where the land allows, for the castle it
     * may grow into (docs/decisions/integracao-dos-geradores.md, step 2b): the hall is raised in its
     * middle and keeps the rest as its grounds. Where there is no room for that, a plot for the
     * hall alone.
     */
    public Optional<Lot> setAsideTownHall(Village village) {
        if (!needsTownHallPlot(village)) {
            return Optional.empty();
        }
        var buildings = content.get().buildings();
        var hall = buildings.stream().filter(type -> type.id().equals(TownHall.ID)).findFirst();
        int templates = hall.stream()
                .flatMap(type -> type.templatesFor(village.site().landscape()).stream())
                .flatMap(template -> blueprints.find(template).stream())
                .mapToInt(found -> Math.max(found.blueprint().width(), found.blueprint().depth()))
                .max().orElse(0);
        int drawn = hall.flatMap(BuildingType::generated).map(BuildingType.Generated::maxSize).orElse(0);
        int own = Math.max(templates, drawn);
        if (own == 0) {
            return Optional.empty();
        }
        int last = Math.max(own, grownSide(buildings, TownHall.ID));
        var planning = new LotPlanning(villages, planner);
        var plot = planning.reserve(village, Plots.of(TownHall.ID), last, last, terrain)
                .or(() -> last > own ? planning.reserve(village, Plots.of(TownHall.ID), own, own, terrain) : Optional.empty());
        plot.ifPresent(set -> CityMustGrow.LOG.info("{} sets a plot of {} aside for its town hall at {}", village.name(),
                set.width(), set.origin()));
        return plot;
    }

    /** The longest side the generator draws any building {@code kind} is improved into, grade after grade. */
    public static int grownSide(List<BuildingType> buildings, ResourceId kind) {
        return GrowthProgram.grownSide(buildings, kind);
    }

    /**
     * Recounts the village's beds from the home POIs on its land. While it improves a building
     * the count never falls: the beds of the house coming down go with it for a while, and the
     * people who sleep there still count as housed until the new ones are in.
     */
    public void countHomes(Village village) {
        int homes = SettlementScanner.homesOn(level, lands.of(village));
        if (village.construction().flatMap(Construction::replaces).isPresent()) {
            homes = Math.max(homes, village.homes());
        }
        if (homes != village.homes()) {
            village.updateHomes(homes);
            villages.save(village);
        }
    }

    /**
     * Raises the village as far as it has earned, or, seen short of its own level for long enough,
     * lets it fall one (decision historia-das-vilas §4); saves it and tells its players of either.
     * The level it reached, if it rose.
     */
    public OptionalInt advance(Village village) {
        var loaded = content.get();
        var diet = loaded.economy().diet();
        var seen = world.apply(village);
        var reached = VillageProgress.advance(village, loaded.levels(), diet, seen);
        reached.ifPresent(risen -> {
            villages.save(village);
            CityMustGrow.LOG.info("{} rises to level {}", village.name(), risen);
            VillageNews.levelUp(level, village, risen);
        });
        VillageProgress.decline(village, loaded.levels(), diet, seen, decline.get()).ifPresent(fell -> {
            villages.save(village);
            CityMustGrow.LOG.info("{} falls to level {} after {} days short of its own", village.name(), fell,
                    decline.get().levelFallAfterDays());
            VillageNews.levelDown(level, village, fell);
        });
        return reached;
    }

    /** How the village is faring now ({@link Condition}). */
    public Condition condition(Village village) {
        return Condition.of(village, prosperity(village));
    }

    /**
     * {@code debug grow why}: the village's level, the highest there is, what it still lacks for
     * the next, and what it is short of for its own, each requirement with what the metrics it
     * reads are worth now.
     */
    public Progress progress(Village village) {
        var loaded = content.get();
        var diet = loaded.economy().diet();
        var seen = world.apply(village);
        var rules = decline.get();
        var shortOf = rules.enabled() ? VillageProgress.shortOf(village, loaded.levels(), diet, seen) : List.<LevelRule.Requirement>of();
        return new Progress(village.level(), loaded.levels().top(),
                read(village, VillageProgress.missing(village, loaded.levels(), diet, seen), seen),
                new Holding(read(village, shortOf, seen), village.life().fortune().shortDays(), rules.levelFallAfterDays()));
    }

    /** Each requirement with what the metrics it reads are worth in the village now. */
    private List<Lacking> read(Village village, List<LevelRule.Requirement> requirements, Metrics seen) {
        var diet = content.get().economy().diet();
        return requirements.stream()
                .map(requirement -> new Lacking(requirement, VillageProgress.readings(village, requirement, diet, seen)))
                .toList();
    }

    /** Where a village stands on the ladder of levels; nothing {@code lacking} at the top. */
    public record Progress(int level, int top, List<Lacking> lacking, Holding holding) {
    }

    /** A requirement of a level that does not hold, and what it reads now. */
    public record Lacking(LevelRule.Requirement requirement, Map<String, Double> readings) {
    }

    /**
     * How a village holds the level it has: what that level asks and it is {@code shortOf} now
     * (nothing where villages do not decline), the days in a row it was judged so, and the days
     * after which it falls one.
     */
    public record Holding(List<Lacking> shortOf, int shortDays, int fallsAfter) {
    }

    public List<BuildingType> needs(Village village) {
        var loaded = content.get();
        return VillageGrowth.needs(village, loaded.progression(), loaded.economy().diet(), cartographer, weighing(village, loaded));
    }

    /** What weighs on the village's choice besides need: what each building costs it, and what it is saving for. */
    private VillageGrowth.Weighing weighing(Village village, WorldContent loaded) {
        return new VillageGrowth.Weighing(type -> units(village, type, loaded),
                Optional.ofNullable(committed.get(village.id())), world.apply(village));
    }

    /** Units of material the building would cost the village now, in its style; 0 without a template. */
    private long units(Village village, BuildingType type, WorldContent loaded) {
        return com.devscafe.citymustgrow.core.app.GrowthCosts.units(village, type,
                (template, target) -> blueprints.find(blueprints.styles().dress(template, target)).map(TemplateBlueprints.Loaded::blueprint),
                loaded.materials());
    }

    /**
     * R2.12, {@code debug grow why}: every need, ranked as the village sees it now, with how hard
     * it presses, the buildings of its ladder and why each is or is not an answer, what the first
     * answer costs, whether the stock affords it, and whether the village is set on it.
     */
    public List<Reason> why(Village village) {
        var loaded = content.get();
        var groups = new LevelItemGroups();
        return ranking(village).stream()
                .map(ranked -> {
                    var template = ranked.answers().stream().findFirst()
                            .flatMap(type -> VillageGrowth.templateFor(village, type))
                            .map(found -> blueprints.styles().dress(found, village));
                    boolean affordable = template.flatMap(blueprints::find)
                            .map(found -> Payment.canPay(village.stockpile(), loaded.materials().costOf(found.blueprint().bill()),
                                    groups))
                            .orElse(false);
                    return new Reason(ranked, template, affordable);
                })
                .toList();
    }

    /** The village's needs in the order it weighs them now, pressing or not: what its lectern shows. */
    public List<GrowthNeeds.Ranked> ranking(Village village) {
        var loaded = content.get();
        return GrowthNeeds.rank(village, loaded.progression(), loaded.economy().diet(), world.apply(village), cartographer,
                type -> units(village, type, loaded), Optional.ofNullable(committed.get(village.id())));
    }

    /** Everything the village's next level asks, met or not ({@link VillageProgress#goals}); empty at the top. */
    public List<VillageProgress.Goal> goals(Village village) {
        var loaded = content.get();
        return VillageProgress.goals(village, loaded.levels(), loaded.economy().diet(), world.apply(village));
    }

    /** The highest level a village can reach with the levels loaded. */
    public int topLevel() {
        return content.get().levels().top();
    }

    /** Every building a village may ever raise, the lowest level first: the tree. */
    public List<BuildingType> tree() {
        return content.get().buildings().stream()
                .sorted(java.util.Comparator.comparingInt(BuildingType::level).thenComparing(BuildingType::id))
                .toList();
    }

    /** The kinds of building improved into {@code better} where they stand; empty for one raised on new land. */
    public List<ResourceId> improvedFrom(ResourceId better) {
        return content.get().progression().improvedFrom(better);
    }

    /** How well the village is doing, 0 to 100 ({@link com.devscafe.citymustgrow.core.rules.Prosperity}). */
    public int prosperity(Village village) {
        return com.devscafe.citymustgrow.core.rules.Prosperity.of(village, content.get().economy().diet()).total();
    }

    /** One line of {@link #why}: the need's ranking, the template of its first answer, whether the village can pay it. */
    public record Reason(GrowthNeeds.Ranked ranked, Optional<ResourceId> template, boolean affordable) {
    }

    /**
     * Decides now, whatever the day: the village rises if it earned its next level, then tries its
     * needs until one building starts.
     */
    public List<VillageGrowth.Attempt> decide(Village village) {
        var profiler = Profiler.get();
        profiler.push("citymustgrow_growth");
        long start = System.nanoTime();
        long drawn = Structures.generated();
        startingNanos = 0;
        try {
            return decideNow(village);
        } finally {
            long took = System.nanoTime() - start;
            profiler.pop();
            if (took > BUDGET_NANOS) {
                // Where the time went is said too: looking for room and starting the work, the rest
                // (weighing the needs, telling the news), and what the generator had to draw.
                CityMustGrow.LOG.warn("{} took {} ms to decide what to build (budget {} ms): {} ms looking for room,"
                                + " {} structures drawn", village.name(), took / 1_000_000.0, BUDGET_NANOS / 1_000_000,
                        startingNanos / 1_000_000.0, Structures.generated() - drawn);
            }
        }
    }

    private List<VillageGrowth.Attempt> decideNow(Village village) {
        // A village that just earned a level decides with what the level opens to it.
        advance(village);
        var loaded = content.get();
        var service = new ConstructionService(villages, planner, loaded.materials(), new LevelItemGroups(), room);
        var program = program(loaded, service);
        // An old hall its successor stands beside comes down before anything new is begun.
        if (calm.test(village) && retireOldSeat(village, program)) {
            return List.of();
        }
        // What the governor ordered down comes down before anything new is begun (decision mao-do-cartografo).
        var ordered = governed.of(village.id());
        if (calm.test(village) && demolishOrdered(village, service, ordered)) {
            return List.of();
        }
        service.sitedBy((target, building, width, depth, land) -> com.devscafe.citymustgrow.core.cartography.Siting.lands(
                governed.of(target.id()), land, com.devscafe.citymustgrow.core.app.Uses.of(loaded.progression(), building), building,
                width, depth));
        // One decision looks for room for several buildings over the same ground: each column is read once.
        var ground = new RememberedTerrain(terrain);
        VillageGrowth.Starter starting = (target, type, template) -> {
            var held = program.held(target, type);
            if (held.isPresent()) {
                return held.get();
            }
            if (stillNoRoom(target, template)) {
                return Outcome.NO_ROOM;
            }
            var outcome = program.raise(target, type, template, ground, governed.of(target.id()).pin()
                    .filter(pin -> pin.building().equals(type.id())).flatMap(com.devscafe.citymustgrow.core.cartography.Pin::lot));
            if (outcome == Outcome.NO_ROOM) {
                noRoom.computeIfAbsent(target.id(), id -> new HashMap<>()).put(template,
                        new NoRoom(List.copyOf(target.plan().lots()), level.getGameTime() + NO_ROOM_RETRY_TICKS));
            }
            return outcome;
        };
        VillageGrowth.Starter starter = (target, type, template) -> {
            long began = System.nanoTime();
            try {
                return starting.start(target, type, template);
            } finally {
                startingNanos += System.nanoTime() - began;
            }
        };
        var attempts = com.devscafe.citymustgrow.core.app.Steering.grow(village, loaded.progression(), loaded.economy().diet(),
                cartographer, weighing(village, loaded), ordered, starter);
        attempts.stream().filter(attempt -> attempt.outcome() == Outcome.STARTED).findFirst()
                .filter(started -> !ordered.fulfilled(started.building()).equals(ordered))
                .ifPresent(started -> governed.put(village.id(), governed.of(village.id()).fulfilled(started.building())));
        commit(village, attempts);
        attempts.forEach(attempt -> log(village, attempt));
        if (!attempts.equals(lastDecision.get(village.id()))) {
            tell(village, attempts);
        }
        lastDecision.put(village.id(), attempts);
        rememberWanted(village, attempts, loaded);
        if (attempts.stream().noneMatch(attempt -> attempt.outcome() == Outcome.STARTED)) {
            openStreet(village, service, loaded);
        }
        return attempts;
    }

    /**
     * The village takes down the first building its governor ordered down that it can (decision
     * mao-do-cartografo): one it built itself, whose people have beds elsewhere, while no other work
     * is under way and the world lets its people change blocks. An order for a building no longer
     * standing is done with. True if a demolition started.
     */
    boolean demolishOrdered(Village village, ConstructionService service, com.devscafe.citymustgrow.core.cartography.Orders ordered) {
        if (ordered.demolitions().isEmpty() || village.construction().isPresent() || worksUnderway.getAsInt() >= mostWorks.getAsInt()
                || !level.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.MOB_GRIEFING)) {
            return false;
        }
        var left = ordered;
        boolean started = false;
        for (var origin : ordered.demolitions()) {
            var lot = GrowthProgram.standing(village).filter(standing -> standing.origin().equals(origin)).findFirst();
            if (lot.isEmpty()) {
                left = left.demolished(origin);
                continue;
            }
            var work = works.of(village.id()).stream().filter(known -> known.lot().equals(lot.get())).findFirst();
            var blueprint = work.flatMap(known -> blueprints.find(known.blueprint()));
            if (blueprint.isPresent()
                    && service.demolish(village, lot.get(), blueprint.get().blueprint(), work.get().rotation()) == Outcome.STARTED) {
                works.forget(village.id(), lot.get());
                left = left.demolished(origin);
                CityMustGrow.LOG.info("{} takes down its {} at {}: its governor ordered it", village.name(), lot.get().building(), origin);
                VillageNews.demolishing(level, village, lot.get().building());
                started = true;
                break;
            }
        }
        if (!left.equals(ordered)) {
            governed.put(village.id(), left);
        }
        return started;
    }

    /**
     * Where the village would put a {@code building} now, under its governor's orders (the screen's
     * proposal): the lot the planner finds for the design the village would pick, nothing paid,
     * nothing kept. Empty if it has no design or no room.
     */
    public Optional<Lot> propose(Village village, ResourceId building) {
        var loaded = content.get();
        return loaded.buildings().stream().filter(known -> known.id().equals(building)).findFirst()
                .flatMap(type -> VillageGrowth.templateFor(village, type))
                .flatMap(template -> blueprints.find(blueprints.styles().dress(template, village)))
                .flatMap(found -> {
                    var land = room == null ? planner.heart(village.site().center()) : room.apply(village);
                    var ground = new RememberedTerrain(terrain);
                    var type = loaded.buildings().stream().filter(known -> known.id().equals(building)).findFirst().orElseThrow();
                    for (var sited : com.devscafe.citymustgrow.core.cartography.Siting.lands(governed.of(village.id()), land,
                            com.devscafe.citymustgrow.core.app.Uses.of(loaded.progression(), building), building,
                            found.blueprint().width(), found.blueprint().depth())) {
                        var lot = planner.plan(building, found.blueprint().width(), found.blueprint().depth(), sited, village.plan(),
                                ground, type.placement());
                        if (lot.isPresent()) {
                            return lot;
                        }
                    }
                    return Optional.<Lot>empty();
                });
    }

    /**
     * A village whose town hall of a higher grade was built on a lot of its own takes the old one
     * down ({@link GrowthProgram#retireOldSeat}); its players hear of it. True if a demolition started.
     */
    boolean retireOldSeat(Village village, GrowthProgram program) {
        var old = program.retireOldSeat(village);
        old.ifPresent(lot -> {
            CityMustGrow.LOG.info("{} takes down its old {} at {}: its new seat stands", village.name(), lot.building(), lot.origin());
            VillageNews.demolishing(level, village, lot.building());
        });
        return old.isPresent();
    }

    /**
     * The growth program of this world (docs/decisions/formula-das-vilas.md): the blueprints and
     * what each village built, as the world keeps them; who may work, as the server and its rules say.
     */
    private GrowthProgram program(WorldContent loaded, ConstructionService service) {
        GrowthProgram.Designs designs = new GrowthProgram.Designs() {
            @Override
            public Optional<com.devscafe.citymustgrow.core.building.Blueprint> find(ResourceId blueprint) {
                return blueprints.find(blueprint).map(TemplateBlueprints.Loaded::blueprint);
            }

            @Override
            public Optional<com.devscafe.citymustgrow.core.building.Blueprint> dressed(ResourceId template, Village village) {
                return blueprints.find(blueprints.styles().dress(template, village)).map(TemplateBlueprints.Loaded::blueprint);
            }
        };
        GrowthProgram.Works built = new GrowthProgram.Works() {
            @Override
            public List<GrowthProgram.Built> of(VillageId village) {
                return works.of(village).stream().map(work -> new GrowthProgram.Built(work.lot(), work.blueprint(), work.rotation())).toList();
            }

            @Override
            public void forget(VillageId village, Lot lot) {
                works.forget(village, lot);
            }
        };
        GrowthProgram.Hands hands = new GrowthProgram.Hands() {
            @Override
            public boolean mayStart(Village village) {
                return calm.test(village) && !(village.construction().isEmpty() && worksUnderway.getAsInt() >= mostWorks.getAsInt());
            }

            @Override
            public int librarian(Village village) {
                return librarian.applyAsInt(village);
            }

            @Override
            public int cartographer(Village village) {
                return cartographer.applyAsInt(village);
            }

            @Override
            public boolean mayTakeDown() {
                return level.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.MOB_GRIEFING);
            }
        };
        return new GrowthProgram(loaded.progression(), service, designs, built, hands);
    }

    /**
     * Debug: the village starts a building of the kind {@code building} now, by the design it would
     * pick itself, whatever its level, its needs, its librarian and the works under way elsewhere
     * say. With {@code free} it is first given what the design costs. Empty if the data pack has no
     * such building.
     */
    public Optional<VillageGrowth.Attempt> force(Village village, ResourceId building, boolean free) {
        var loaded = content.get();
        var type = loaded.buildings().stream().filter(known -> known.id().equals(building)).findFirst();
        if (type.isEmpty()) {
            return Optional.empty();
        }
        var template = VillageGrowth.templateFor(village, type.get());
        if (template.isEmpty()) {
            return Optional.of(new VillageGrowth.Attempt(building, building, Outcome.NO_TEMPLATE));
        }
        var service = new ConstructionService(villages, planner, loaded.materials(), new LevelItemGroups(), room);
        if (!com.devscafe.citymustgrow.core.app.BuilderSlots.free(village)) {
            return Optional.of(new VillageGrowth.Attempt(building, template.get(), Outcome.BUSY));
        }
        if (free) {
            blueprints.find(blueprints.styles().dress(template.get(), village))
                    .ifPresent(found -> service.grant(village, found.blueprint(), LevelItemGroups::first));
        }
        var outcome = program(loaded, service).raise(village, type.get(), template.get(), new RememberedTerrain(terrain));
        var attempt = new VillageGrowth.Attempt(building, template.get(), outcome);
        log(village, attempt);
        return Optional.of(attempt);
    }

    /** A city looks for a building in its main street's way this often. */
    static final long STREET_LOOK_TICKS = GameTime.TICKS_PER_DAY;

    /**
     * A city with nothing else to start opens its main street: if one house it built, alone,
     * stands in the way from the square to a gate ({@link com.devscafe.citymustgrow.core.planning.Streets#inTheWay}),
     * it takes the house down ({@link ConstructionService#demolish}: only with free beds for whoever
     * lives there). Looked at once a day. True if a demolition started.
     */
    boolean openStreet(Village village, ConstructionService service, WorldContent loaded) {
        long now = level.getGameTime();
        var last = streetLooked.get(village.id());
        if (VillageLevel.of(village) < VillageLevel.CITY || village.construction().isPresent() || !calm.test(village)
                || !level.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.MOB_GRIEFING)
                || worksUnderway.getAsInt() >= mostWorks.getAsInt()
                || librarian.applyAsInt(village) < 1 || cartographer.applyAsInt(village) < 1
                || (last != null && now >= last && now - last < STREET_LOOK_TICKS)) {
            return false;
        }
        streetLooked.put(village.id(), now);
        var built = works.of(village.id());
        var houses = GrowthProgram.standing(village)
                .filter(lot -> loaded.progression().improves(lot.building()))
                // The town hall, whatever its grade, is never taken down for a street.
                .filter(lot -> !VillageLevel.isTownHall(lot.building()))
                .filter(lot -> built.stream().anyMatch(work -> work.lot().equals(lot)))
                .toList();
        var blocking = inTheStreetsWay.apply(village, houses);
        var work = blocking.flatMap(lot -> built.stream().filter(known -> known.lot().equals(lot)).findFirst());
        var blueprint = work.flatMap(known -> blueprints.find(known.blueprint()));
        if (blueprint.isEmpty()
                || service.demolish(village, work.get().lot(), blueprint.get().blueprint(), work.get().rotation()) != Outcome.STARTED) {
            return false;
        }
        // The building is no more: nothing of it is repaired while it comes down.
        works.forget(village.id(), work.get().lot());
        CityMustGrow.LOG.info("{} takes down its {} at {} to open its main street", village.name(),
                work.get().lot().building(), work.get().lot().origin());
        VillageNews.demolishing(level, village, work.get().lot().building());
        return true;
    }

    /** Whether the village looked for room for this template not long ago, with the lots it has now, and found none. */
    private boolean stillNoRoom(Village village, ResourceId template) {
        var known = noRoom.getOrDefault(village.id(), Map.of()).get(template);
        long now = level.getGameTime();
        return known != null && now < known.retryAt() && known.retryAt() - now <= NO_ROOM_RETRY_TICKS
                && known.lots().equals(village.plan().lots());
    }

    /**
     * R2.12: once a building starts the village is set on nothing; while it saves for one (the first
     * it could not afford), it stays set on that one.
     */
    private void commit(Village village, List<VillageGrowth.Attempt> attempts) {
        if (attempts.stream().anyMatch(attempt -> attempt.outcome() == Outcome.STARTED)) {
            committed.remove(village.id());
            return;
        }
        attempts.stream().filter(attempt -> attempt.outcome() == Outcome.CANNOT_AFFORD).findFirst()
                .ifPresent(saving -> committed.put(village.id(), saving.building()));
    }

    /** The building the village is saving for, if any. */
    public Optional<ResourceId> committedTo(VillageId village) {
        return Optional.ofNullable(committed.get(village));
    }

    /**
     * The market wants the materials of the most urgent building the village could not afford
     * (Phase 4 demand); once something starts, or nothing was short of materials, it wants none.
     */
    private void rememberWanted(Village village, List<VillageGrowth.Attempt> attempts, WorldContent loaded) {
        boolean started = attempts.stream().anyMatch(attempt -> attempt.outcome() == Outcome.STARTED);
        var unaffordable = started ? Optional.<VillageGrowth.Attempt>empty() : attempts.stream()
                .filter(attempt -> attempt.outcome() == Outcome.CANNOT_AFFORD).findFirst();
        unaffordable.flatMap(attempt -> blueprints.find(blueprints.styles().dress(attempt.template(), village)))
                .map(found -> loaded.materials().costOf(found.blueprint().bill()))
                .ifPresentOrElse(cost -> wanted.put(village.id(), Map.copyOf(cost)), () -> wanted.remove(village.id()));
    }

    /** What the village's market wants in stock for its next building (empty if nothing). */
    public Map<MaterialKey, Long> materialsWanted(VillageId village) {
        return wanted.getOrDefault(village, Map.of());
    }

    /**
     * Decision village-progression §15: what the building the village wants most costs it now, whatever
     * holds it back today (a night's threats, no cartographer yet): the one it is saving for, else the
     * first answer of the first need that presses. Unlike {@link #materialsWanted}, which only a
     * decision that could not pay sets, this is known every day. Empty if nothing presses.
     */
    public Map<MaterialKey, Long> nextBill(Village village) {
        var loaded = content.get();
        var reasons = why(village).stream()
                .filter(reason -> reason.ranked().wanted() && reason.template().isPresent())
                .toList();
        return reasons.stream().filter(reason -> reason.ranked().committed()).findFirst()
                .or(() -> reasons.stream().findFirst())
                .flatMap(reason -> reason.template().flatMap(blueprints::find))
                .<Map<MaterialKey, Long>>map(found -> Map.copyOf(loaded.materials().costOf(found.blueprint().bill())))
                .orElse(Map.of());
    }

    /** What the village tried at its last decision since the server started (empty if none). */
    public List<VillageGrowth.Attempt> lastDecision(VillageId village) {
        return lastDecision.getOrDefault(village, List.of());
    }

    /**
     * Players in the village hear what it starts; else what holds back the first building it wants:
     * it lacks materials for it, or (third playtest: the village stopped with nothing said) it can
     * pay but finds no room on its land.
     */
    private void tell(Village village, List<VillageGrowth.Attempt> attempts) {
        var started = attempts.stream().filter(attempt -> attempt.outcome() == Outcome.STARTED).findFirst();
        if (started.isPresent()) {
            var joined = village.latest().map(Construction::absorbs).orElse(List.of()).stream().findFirst();
            village.latest().flatMap(Construction::replaces).ifPresentOrElse(
                    old -> joined.ifPresentOrElse(
                            neighbour -> VillageNews.joining(level, village, old.lot().building(), neighbour.lot().building(),
                                    started.get().building()),
                            () -> VillageNews.improving(level, village, old.lot().building(), started.get().building())),
                    () -> VillageNews.started(level, village, started.get().building()));
            return;
        }
        attempts.stream()
                .filter(attempt -> attempt.outcome() == Outcome.CANNOT_AFFORD || attempt.outcome() == Outcome.NO_ROOM)
                .findFirst()
                .ifPresent(held -> {
                    if (held.outcome() == Outcome.NO_ROOM) {
                        VillageNews.noRoom(level, village, held.building());
                    } else {
                        VillageNews.wants(level, village, held.building());
                    }
                });
    }

    private static void log(Village village, VillageGrowth.Attempt attempt) {
        if (attempt.outcome() == Outcome.STARTED) {
            var latest = village.latest();
            latest.flatMap(Construction::replaces).ifPresent(old -> latest.map(Construction::absorbs).orElse(List.of()).stream()
                    .findFirst()
                    .ifPresentOrElse(neighbour -> CityMustGrow.LOG.info("{} joins its {} at {} and its {} at {} into a {}",
                                    village.name(), old.lot().building(), old.lot().origin(), neighbour.lot().building(),
                                    neighbour.lot().origin(), attempt.building()),
                            () -> CityMustGrow.LOG.info("{} improves its {} at {} into a {}", village.name(), old.lot().building(),
                                    old.lot().origin(), attempt.building())));
            CityMustGrow.LOG.info("{} starts a {} ({})", village.name(), attempt.building(),
                    village.latest().map(started -> Look.template(started.blueprint())).orElse(attempt.template()));
        } else {
            CityMustGrow.LOG.debug("{} cannot build a {} ({}): {}", village.name(), attempt.building(), attempt.template(),
                    attempt.outcome());
        }
    }

    private boolean isActive(Village village) {
        return level.isPositionEntityTicking(toBlockPos(village));
    }

    private static BlockPos toBlockPos(Village village) {
        var center = village.site().center();
        return new BlockPos(center.x(), center.y(), center.z());
    }
}
