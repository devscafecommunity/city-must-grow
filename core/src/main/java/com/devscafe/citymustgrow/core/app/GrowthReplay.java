package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.app.ConstructionService.Outcome;
import com.devscafe.citymustgrow.core.building.BuildingType;
import com.devscafe.citymustgrow.core.defense.Walls;
import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.economy.Economy;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.rules.RuleBook;
import com.devscafe.citymustgrow.core.sim.StandardSystems;
import com.devscafe.citymustgrow.core.sim.VillageSimulator;
import com.devscafe.citymustgrow.core.economy.ItemGroups;
import com.devscafe.citymustgrow.core.economy.MaterialCosts;
import com.devscafe.citymustgrow.core.planning.Footpaths;
import com.devscafe.citymustgrow.core.planning.Avenues;
import com.devscafe.citymustgrow.core.planning.LotPlanner;
import com.devscafe.citymustgrow.core.planning.Terrain;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.rules.LevelLadder;
import com.devscafe.citymustgrow.core.rules.Metrics;
import com.devscafe.citymustgrow.core.rules.VillageWork;
import com.devscafe.citymustgrow.core.structure.FoundingHall;
import com.devscafe.citymustgrow.core.village.Construction;
import com.devscafe.citymustgrow.core.village.Land;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Outline;
import com.devscafe.citymustgrow.core.village.Plots;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;

/**
 * A village's growth played dry (docs/decisions/formula-das-vilas.md, step 2): the same program the
 * living village runs, day after day, with no world, so
 * {@code replay(seed, site, terrain, n)} is what that village would have built in its first n
 * steps. A generated village is that list ({@link Result#steps}): small, large or a capital, the
 * same function at different n.
 *
 * <p>Each day goes by as in the living village's abstract simulation ({@link StandardSystems}: its
 * people work, eat, are born into free beds, settlers come while it is young), then the village
 * meets and decides ({@link VillageGrowth} chooses, {@link GrowthProgram} raises). What it does
 * without:
 * <ul>
 *   <li>Its beds are those of the buildings standing; each finished building's footpath is laid
 *   once the village lays paths, its columns ways the next one joins.</li>
 *   <li>A town hires its guards (one in four of its people, from level {@link VillageLevel#TOWN});
 *   its wall is drawn round it when it wants one, and again when it grows past it; its allies are
 *   what the world around it says ({@link Goal#allies}).</li>
 *   <li>One building is started a day, so the steps come one by one and {@code replay(n)} is always
 *   the start of {@code replay(n + 1)}.</li>
 * </ul>
 * Deterministic: the village's id, and so its random and every choice of design, follows the
 * world's seed and the site; nothing is read from the order things were generated in.
 */
public final class GrowthReplay {

    /** At most this many days are played, whatever the goal. */
    public static final int MOST_DAYS = 3_000;
    /** A village that starts nothing for this many days running has stopped growing. */
    public static final int STUCK_DAYS = 60;

    /** What the data pack says, as the replay needs it. */
    public record Content(Progression progression, Economy economy, RuleBook rules, MaterialCosts costs, ItemGroups groups,
                          Map<ResourceId, Long> founding) {

        public Content {
            founding = Map.copyOf(founding);
            Objects.requireNonNull(progression, "progression");
            Objects.requireNonNull(economy, "economy");
            Objects.requireNonNull(rules, "rules");
            Objects.requireNonNull(costs, "costs");
            Objects.requireNonNull(groups, "groups");
        }

        Diet diet() {
            return economy.diet();
        }

        LevelLadder levels() {
            return progression.levels();
        }

        List<BuildingType> buildings() {
            return progression.buildings();
        }
    }

    /**
     * How far to play: at most {@code steps} steps, or until the village reaches {@code level};
     * {@code allies}, villages the world says stand with it (a capital needs two); and never more
     * than {@code days} days (nor {@link #MOST_DAYS}): what the world's generation can afford.
     */
    public record Goal(int steps, int level, int allies, int days) {

        public Goal(int steps, int level, int allies) {
            this(steps, level, allies, MOST_DAYS);
        }

        public static Goal steps(int steps) {
            return new Goal(steps, Integer.MAX_VALUE, 0);
        }

        public static Goal level(int level) {
            return new Goal(Integer.MAX_VALUE, level, 0);
        }

        public Goal withAllies(int count) {
            return new Goal(steps, level, count, days);
        }

        /** The same goal, played at most {@code most} days. */
        public Goal withDays(int most) {
            return new Goal(steps, level, allies, most);
        }
    }

    /** What a step did. */
    public enum Kind {
        /** A building on a lot of its own. */
        BUILT,
        /** A building improved into a better one where it stands. */
        IMPROVED,
        /** A building grown over its neighbour, the two lots one. */
        JOINED,
        /** An old town hall taken down: its successor stands. */
        RETIRED,
        /** The village's first wall, drawn round it. */
        WALL
    }

    /**
     * One step of the growth, in order: what was raised ({@code building}, its {@code blueprint}
     * turned by {@code rotation} on {@code lot}); for an improvement or a joining, the lots it
     * replaced; the village's level once it stood; the footpaths laid then (each building's own, and
     * any that were waiting for the village to lay paths); {@code wall}, the wall's columns when the
     * step drew it (the first wall, or one drawn again round a village that grew past it), else none:
     * the wall after step k is the last one drawn up to it.
     */
    public record Step(int index, int day, Kind kind, ResourceId building, Optional<Lot> lot, Optional<ResourceId> blueprint,
                       int rotation, List<Lot> replaced, int level, List<Position> footpaths, List<Position> wall) {

        public Step {
            replaced = List.copyOf(replaced);
            footpaths = List.copyOf(footpaths);
            wall = List.copyOf(wall);
        }
    }

    /** Why the replay stopped. */
    public enum Stop {
        /** It took the steps asked. */
        STEPS,
        /** It reached the level asked. */
        LEVEL,
        /** It decided nothing more: no need presses, or nothing it needs has room. */
        STUCK,
        /** {@link #MOST_DAYS} were played, or the goal's days. */
        DAYS
    }

    /** The village as the steps left it, the steps, why it stopped, and every column of way laid. */
    public record Result(Village village, List<Step> steps, Stop stop, List<Position> ways, List<VillageGrowth.Attempt> lastTried) {

        public Result {
            steps = List.copyOf(steps);
            ways = List.copyOf(ways);
            lastTried = List.copyOf(lastTried);
        }

        public Result(Village village, List<Step> steps, Stop stop, List<Position> ways) {
            this(village, steps, stop, ways, List.of());
        }

        /** The wall as the steps left it: the last one drawn; none if the village never walled itself. */
        public List<Position> wall() {
            return steps.reversed().stream().map(Step::wall).filter(drawn -> !drawn.isEmpty()).findFirst().orElse(List.of());
        }

        /** The buildings standing at the end, as the village knows them. */
        public List<Lot> standing() {
            return GrowthProgram.standing(village).toList();
        }
    }

    private final Content content;
    private final GrowthProgram.Designs designs;
    private final Terrain terrain;
    private final List<Position> neighbours;
    private final Goal goal;
    private final long worldSeed;
    private final Village village;
    private final List<GrowthProgram.Built> built = new ArrayList<>();
    /** Columns of way laid so far: footpaths and bridges, each column at the height it is walked. */
    private final TreeMap<Long, Integer> paved = new TreeMap<>();
    private final List<Position> ways = new ArrayList<>();
    /** Buildings that stand and have no footpath yet (the village lays them once it does paths). */
    private final List<GrowthProgram.Built> unconnected = new ArrayList<>();
    private final List<Step> steps = new ArrayList<>();
    private List<Position> wall = List.of();
    private int day;
    /** Whether the wall stood round the lots it was last looked at with. */
    private List<Position> closedWall = List.of();
    private List<Lot> closedLots = List.of();
    private boolean closed;
    private java.util.function.BiPredicate<Integer, Integer> inside = (x, z) -> false;
    /** The lots the wall's line was last drawn round, and that line. */
    private List<Lot> outlined = List.of();
    private List<Position> outline = List.of();
    /** The building the village is saving for (R2.12), if any. */
    private Optional<ResourceId> committed = Optional.empty();
    /** The founders are grown people. */
    static final long FOUNDERS_AGE_DAYS = 20;

    private final Optional<GrowthProgram.Built> hall;

    private GrowthReplay(Content content, GrowthProgram.Designs designs, VillageSite site, long worldSeed, Terrain terrain,
                         Collection<Position> neighbours, Goal goal, Optional<GrowthProgram.Built> hall) {
        this.hall = hall;
        this.content = content;
        this.designs = designs;
        this.terrain = terrain;
        this.neighbours = List.copyOf(neighbours);
        this.goal = goal;
        this.worldSeed = worldSeed;
        this.village = Village.found(id(worldSeed, site.center()), site, "", worldSeed, 0L);
    }

    /**
     * Plays the growth of a village founded on {@code site} in a world of {@code worldSeed}, over
     * {@code terrain}, as far as {@code goal} says; {@code neighbours}, the centers of the villages
     * around it (its land keeps clear of them). {@code designs} gives the blueprints it builds from.
     */
    public static Result replay(Content content, GrowthProgram.Designs designs, VillageSite site, long worldSeed,
                                Terrain terrain, Collection<Position> neighbours, Goal goal) {
        return new GrowthReplay(content, designs, site, worldSeed, terrain, neighbours, goal, Optional.empty()).run();
    }

    /**
     * As {@link #replay}, for a village born with its town hall ({@code hall}: a village the world
     * generates stands as its founding hall first, its bell, the site's center, inside it). The hall
     * is no step: the steps are what the village raised after.
     */
    public static Result replay(Content content, GrowthProgram.Designs designs, VillageSite site, long worldSeed,
                                Terrain terrain, Collection<Position> neighbours, Goal goal, GrowthProgram.Built hall) {
        return new GrowthReplay(content, designs, site, worldSeed, terrain, neighbours, goal, Optional.of(hall)).run();
    }

    /** The village's id: the world's seed and the site, so the same village is grown wherever it is asked for. */
    static VillageId id(long worldSeed, Position center) {
        long place = center.x() * 0x9E3779B97F4A7C15L ^ center.z() * 0xC2B2AE3D27D4EB4FL;
        return new VillageId(new UUID(worldSeed ^ 0x5DEECE66DL, place));
    }

    private Result run() {
        var repository = new OneVillage(village);
        var planner = new LotPlanner(LotPlanner.Settings.defaults(), center -> Avenues.of(worldSeed, center));
        var ground = new Paved();
        var service = new ConstructionService(repository, planner, content.costs(), content.groups(),
                target -> Land.of(target.site().center(), Outline.of(target), neighbours));
        var program = new GrowthProgram(content.progression(), service, designs, new Kept(), GrowthProgram.Hands.ALWAYS);
        hall.ifPresentOrElse(born -> {
            // Taken as the village's own at once, as a generated village takes its founding hall.
            village.plan().add(born.lot());
            built.add(born);
            forecourt(born).forEach(this::pave);
        }, () -> new LotPlanning(repository, planner).reserve(village, Plots.of(VillageLevel.TOWN_HALL), hallPlot(), hallPlot(),
                ground).or(() -> new LotPlanning(repository, planner).reserve(village, Plots.of(VillageLevel.TOWN_HALL), hallSide(),
                hallSide(), ground)));
        var days = new VillageSimulator(StandardSystems.of(content.economy(), content.rules()), Integer.MAX_VALUE);
        // Born as a generated village is: its founders, and the provisions they bring.
        content.founding().forEach(village.stockpile()::deposit);
        for (int founder = 0; founder < FoundingHall.FOUNDERS; founder++) {
            village.census().arrive(-FOUNDERS_AGE_DAYS * GameTime.TICKS_PER_DAY);
        }
        int idle = 0;
        int most = Math.min(MOST_DAYS, goal.days());
        for (int day = 0; day < most; day++) {
            // The day goes by as it would (work, food, births, settlers), then the village meets.
            days.advanceTo(village, (day + 1L) * GameTime.TICKS_PER_DAY);
            house();
            VillageProgress.advance(village, content.levels(), content.diet(), world());
            if (steps.size() >= goal.steps()) {
                return result(Stop.STEPS);
            }
            if (village.level() >= goal.level()) {
                return result(Stop.LEVEL);
            }
            this.day = day;
            idle = step(program, service, ground) ? 0 : idle + 1;
            if (idle >= STUCK_DAYS) {
                return result(Stop.STUCK);
            }
        }
        return result(Stop.DAYS);
    }

    private Result result(Stop stop) {
        return new Result(village, steps, stop, ways, lastTried);
    }

    /** What the village tried on the last day it decided, and how each went: why a village that stopped stopped. */
    private List<VillageGrowth.Attempt> lastTried = List.of();

    /** One step: an old hall down, the wall, or the building the village decides on. False if nothing was done. */
    private boolean step(GrowthProgram program, ConstructionService service, Terrain ground) {
        var retired = program.retireOldSeat(village);
        if (retired.isPresent()) {
            village.construction().ifPresent(demolition -> village.plan().remove(demolition.lot()));
            village.finishConstruction();
            built.removeIf(work -> work.lot().equals(retired.get()));
            unconnected.removeIf(work -> work.lot().equals(retired.get()));
            record(Kind.RETIRED, retired.get().building(), Optional.of(retired.get()), Optional.empty(), 0, List.of(),
                    List.of(), List.of());
            return true;
        }
        if (wall.isEmpty() && wallWanted()) {
            // The first wall is a work of days, alongside the buildings: drawn now, whole.
            wall = outline();
            record(Kind.WALL, VillageWork.WALL.id(), Optional.empty(), Optional.empty(), 0, List.of(), List.of(), wall);
            return true;
        }
        var started = new ArrayList<Construction>();
        VillageGrowth.Starter starter = (target, type, template) -> {
            // One at a time: the steps come one by one, whatever builder's tables the village has.
            if (!started.isEmpty()) {
                return Outcome.BUSY;
            }
            var outcome = program.raise(target, type, template, ground);
            if (outcome == Outcome.STARTED) {
                target.latest().ifPresent(started::add);
            }
            return outcome;
        };
        var attempts = VillageGrowth.grow(village, content.progression(), content.diet(), VillageGrowth.ANY_LEVEL, weighing(),
                starter);
        lastTried = attempts;
        // R2.12: while it saves for a building it cannot afford, the village stays set on it.
        committed = started.isEmpty() ? attempts.stream().filter(attempt -> attempt.outcome() == Outcome.CANNOT_AFFORD)
                .map(VillageGrowth.Attempt::building).findFirst().or(() -> committed) : Optional.empty();
        if (started.isEmpty()) {
            return false;
        }
        finish(started.getFirst(), service);
        return true;
    }

    /** The building just started stands: known as built, lived in, and joined to the square once paths are laid. */
    private void finish(Construction work, ConstructionService service) {
        var replaced = new ArrayList<Lot>();
        work.replaces().ifPresent(old -> replaced.add(old.lot()));
        work.absorbs().forEach(old -> replaced.add(old.lot()));
        built.removeIf(known -> replaced.contains(known.lot()));
        unconnected.removeIf(known -> replaced.contains(known.lot()));
        var done = new GrowthProgram.Built(work.lot(), work.blueprint(), work.rotation());
        built.add(done);
        unconnected.add(done);
        village.focus(work);
        service.finish(village);
        house();
        VillageProgress.advance(village, content.levels(), content.diet(), world());
        var kind = !work.absorbs().isEmpty() ? Kind.JOINED : work.replaces().isPresent() ? Kind.IMPROVED : Kind.BUILT;
        var paths = layPaths();
        // A village that grew past its wall draws it again round what it is now, as the cartographer does.
        List<Position> redrawn = List.of();
        if (!wall.isEmpty() && wallWanted()) {
            wall = outline();
            redrawn = wall;
        }
        record(kind, work.lot().building(), Optional.of(work.lot()), Optional.of(work.blueprint()), work.rotation(), replaced,
                paths, redrawn);
    }

    private void record(Kind kind, ResourceId building, Optional<Lot> lot, Optional<ResourceId> blueprint, int rotation,
                        List<Lot> replaced, List<Position> footpaths, List<Position> walled) {
        steps.add(new Step(steps.size(), day, kind, building, lot, blueprint, rotation, replaced, village.level(), footpaths,
                walled));
    }

    /**
     * The footpaths of the buildings that have none, if the village lays paths now (a need asks for
     * them, as in the living village): each from its door, at its floor, to the nearest way or the
     * square; the columns laid become ways the next one may join.
     */
    private List<Position> layPaths() {
        if (!ordered(VillageWork.PATHS)) {
            return List.of();
        }
        var laid = new ArrayList<Position>();
        var ground = Footpaths.over(new Paved());
        for (var work : List.copyOf(unconnected)) {
            unconnected.remove(work);
            var front = designs.find(work.blueprint()).map(found -> found.front().rotated(work.rotation()));
            var lot = work.lot();
            var facing = front.orElse(com.devscafe.citymustgrow.core.building.Facing.NORTH);
            var door = Footpaths.outside(lot, Optional.empty(), facing.dx(), facing.dz());
            var lots = village.plan().lots().stream().filter(other -> !Plots.isPlot(other)).toList();
            // The avenue it fronts is laid out to it first: its own path then joins the avenue.
            for (var column : Avenues.of(worldSeed, village.site().center()).towards(lot, lots, new Paved())) {
                pave(column);
                laid.add(column);
            }
            var path = Footpaths.smooth(Footpaths.plan(door, lot.origin().y(), village.site().center(),
                    Footpaths.PLAZA_RADIUS, lots, ground));
            var bridges = Footpaths.bridges(path, ground);
            for (var column : path) {
                pave(column);
                laid.add(column);
            }
            bridges.forEach(this::pave);
        }
        return laid;
    }

    /**
     * The forecourt of a hall born on the village's center (a generated village's: its bell hangs in
     * it): a strip of way before its door, {@link #FORECOURT_DEPTH} deep and as wide as the plaza.
     * The plaza round the bell is inside the hall, where no footpath goes; the forecourt is the
     * square the village's footpaths join instead. The generated village lays it as its first ways.
     */
    private List<Position> forecourt(GrowthProgram.Built hall) {
        var facing = designs.find(hall.blueprint()).map(found -> found.front().rotated(hall.rotation()))
                .orElse(com.devscafe.citymustgrow.core.building.Facing.NORTH);
        var door = Footpaths.outside(hall.lot(), Optional.empty(), facing.dx(), facing.dz());
        var columns = new ArrayList<Position>();
        for (int out = 0; out < FORECOURT_DEPTH; out++) {
            for (int along = -Footpaths.PLAZA_RADIUS; along <= Footpaths.PLAZA_RADIUS; along++) {
                int x = door.x() + out * facing.dx() + along * Math.abs(facing.dz());
                int z = door.z() + out * facing.dz() + along * Math.abs(facing.dx());
                var ground = terrain.column(x, z);
                if (ground.surface() == Terrain.Surface.BUILDABLE) {
                    columns.add(new Position(x, ground.groundY(), z));
                }
            }
        }
        return columns;
    }

    /** How many columns deep a born hall's forecourt is. */
    static final int FORECOURT_DEPTH = 2;

    private void pave(Position column) {
        if (paved.put(key(column.x(), column.z()), column.y()) == null) {
            ways.add(column);
        }
    }

    private static long key(int x, int z) {
        return ((long) x << 32) ^ (z & 0xFFFFFFFFL);
    }

    /**
     * The village wants its wall (a need orders it, as it does while the wall is not closed): it has
     * none yet, or has grown past the one it has.
     */
    private boolean wallWanted() {
        return !wallClosed() && ordered(VillageWork.WALL);
    }

    /**
     * Whether the wall stands round the village as it is: drawn, and no lot reaching past it. The
     * living village's wall is closed when no column of it is left to build; here a wall is built as
     * soon as it is drawn, so it is open only when the village grew past it.
     */
    private boolean wallClosed() {
        if (wall.isEmpty()) {
            return false;
        }
        var lots = village.plan().lots();
        if (!wall.equals(closedWall) || !lots.equals(closedLots)) {
            // Read many times a day (every need asks): worked out again only when the wall or the lots change.
            if (!wall.equals(closedWall)) {
                inside = Walls.interior(wall);
            }
            closedWall = wall;
            closedLots = List.copyOf(lots);
            closed = lots.stream().allMatch(lot -> inside.test(lot.origin().x(), lot.origin().z())
                    && inside.test(lot.maxX(), lot.maxZ()) && inside.test(lot.origin().x(), lot.maxZ())
                    && inside.test(lot.maxX(), lot.origin().z()))
                    // A lot the line runs through all the same (its margin is the outline's): drawn anew, it stays so.
                    || wall.equals(outline());
        }
        return closed;
    }

    /** The wall's line round the village's lots now; drawn again only when its lots change. */
    private List<Position> outline() {
        var lots = village.plan().lots();
        if (!lots.equals(outlined)) {
            outlined = List.copyOf(lots);
            outline = Walls.outline(Outline.of(village), village.site().center());
        }
        return outline;
    }

    private boolean ordered(VillageWork work) {
        return GrowthNeeds.ordered(village, content.progression(), content.diet(), world()).contains(work);
    }

    /** The village's beds: those of the buildings standing, as the world counts them. */
    private void house() {
        int beds = built.stream().flatMap(work -> designs.find(work.blueprint()).stream())
                .mapToInt(ConstructionService::beds).sum();
        if (beds != village.homes()) {
            village.updateHomes(beds);
        }
    }

    /** What only the world knows, as the dry run makes it up: its guards, its wall, its allies. */
    private Metrics world() {
        int guards = village.level() >= VillageLevel.TOWN ? village.population() / 4 : 0;
        // Its works that are no building are done as they are asked: no dark spot left, no bridge,
        // no street missing. Footpaths are laid with the buildings, so none waits but those of
        // buildings standing before the village laid paths.
        return VillageProgress.seen(Map.of(
                VillageProgress.GUARDS, () -> guards,
                VillageProgress.WALL_CLOSED, () -> wallClosed() ? 1 : 0,
                VillageProgress.UNCONNECTED, unconnected::size,
                VillageProgress.ALLIES, goal::allies,
                VillageProgress.ROUTES, goal::allies));
    }

    private VillageGrowth.Weighing weighing() {
        return new VillageGrowth.Weighing(this::units, committed, world());
    }

    /** What the building would cost the village, in units of material: it still weighs that as it chooses. */
    private long units(BuildingType type) {
        return GrowthCosts.units(village, type, designs::dressed, content.costs());
    }

    /** The side of the town hall's plot: room for the castle it may grow into. */
    private int hallPlot() {
        return Math.max(hallSide(), GrowthProgram.grownSide(content.buildings(), VillageLevel.TOWN_HALL));
    }

    /** The side of the largest town hall the village may raise first. */
    private int hallSide() {
        var hall = content.buildings().stream().filter(type -> type.id().equals(VillageLevel.TOWN_HALL)).findFirst();
        int templates = hall.stream().flatMap(type -> type.templatesFor(village.site().landscape()).stream())
                .flatMap(template -> designs.find(template).stream())
                .mapToInt(found -> Math.max(found.width(), found.depth()))
                .max().orElse(0);
        int drawn = hall.flatMap(BuildingType::generated).map(BuildingType.Generated::maxSize).orElse(0);
        return Math.max(templates, drawn);
    }

    /** The terrain with the ways laid so far on it. */
    private final class Paved implements Terrain {
        @Override
        public Column column(int x, int z) {
            var way = paved.get(key(x, z));
            return way != null ? new Column(way, Surface.WAY) : terrain.column(x, z);
        }
    }

    /** What the village built, kept by the replay. */
    private final class Kept implements GrowthProgram.Works {
        @Override
        public List<GrowthProgram.Built> of(VillageId id) {
            return List.copyOf(built);
        }

        @Override
        public void forget(VillageId id, Lot lot) {
            built.removeIf(work -> work.lot().equals(lot));
        }
    }

    /** The one village of the replay: saving it keeps it as it is. */
    private record OneVillage(Village village) implements VillageRepository {
        @Override
        public Optional<Village> find(VillageId id) {
            return village.id().equals(id) ? Optional.of(village) : Optional.empty();
        }

        @Override
        public List<Village> all() {
            return List.of(village);
        }

        @Override
        public void save(Village saved) {
        }

        @Override
        public void remove(VillageId id) {
        }
    }
}
