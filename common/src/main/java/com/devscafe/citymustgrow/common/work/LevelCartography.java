package com.devscafe.citymustgrow.common.work;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.building.LevelConstruction;
import com.devscafe.citymustgrow.common.building.LevelFootpaths;
import com.devscafe.citymustgrow.common.building.LevelItemGroups;
import com.devscafe.citymustgrow.common.building.TemplateBlueprints;
import com.devscafe.citymustgrow.common.defense.VillageOutline;
import com.devscafe.citymustgrow.common.defense.WallWalk;
import com.devscafe.citymustgrow.core.app.WallPiece;
import com.devscafe.citymustgrow.core.app.WallPieces;
import com.devscafe.citymustgrow.core.building.BuildOrder;
import com.devscafe.citymustgrow.core.building.Orientation;
import com.devscafe.citymustgrow.core.building.Placement;
import com.devscafe.citymustgrow.core.defense.WallPlan;
import com.devscafe.citymustgrow.core.defense.WallPosts;
import com.devscafe.citymustgrow.core.defense.Walls;
import com.devscafe.citymustgrow.core.economy.MaterialCosts;
import com.devscafe.citymustgrow.core.economy.Payment;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.planning.Bridges;
import com.devscafe.citymustgrow.core.planning.Streets;
import com.devscafe.citymustgrow.core.structure.StructureRecipe;
import com.devscafe.citymustgrow.core.rules.VillageWork;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The cartographer's works in the world, once the village has its town hall: first the bridges
 * its footpaths need over water ({@link LevelFootpaths#bridges}), a plank deck at the water's
 * surface; then its main street, from the square to the gates ({@link LevelStreets}); then its
 * wall ({@link Walls}), column by column on natural ground, leaving the gateways and every way
 * that crosses it open. The wall is raised only where it can stand and shuts something out
 * ({@link WallPlan}: never in water, nor on a scrap of land between two waters); a wall of whole
 * blocks has stairs up to its walk. Each block is paid from the village's stock when laid; a
 * village short of material waits, and a spot nobody could get to is left for later
 * ({@link #giveUp}). Once the wall of whole blocks is laid, its towers and gatehouses
 * ({@link WallPieces}) are raised across it, one at a time, each paid for whole when started and
 * then built block by block from its foot, as a builder raises a house; the wall's columns where
 * one stands come down when it is started, and it is taken down again when the wall no longer runs
 * through it (the village grew past it, or its wall rose to another stone).
 */
public final class LevelCartography {

    /** The bridges are planned again this often (new buildings, new paths). */
    static final long PLAN_EVERY = GameTime.TICKS_PER_DAY;
    /** Whether there is work is looked at again this often, per village. */
    static final long LOOK_EVERY = 200;
    /** The village's outline (and so its wall) is drawn again this often. */
    static final long OUTLINE_EVERY = 1_200;
    /** Ways crossing the ring needed for them to be its only gates. */
    static final int MIN_WAY_GATES = 2;
    /** A spot the cartographer could not get to is not tried again for this long. */
    static final long GIVE_UP_TICKS = GameTime.TICKS_PER_DAY / 4;
    /** A column someone stands in is tried again after this long. */
    static final long STAND_CLEAR_TICKS = 100;
    /** The walk on the wall is looked at again this often: what of it stands, its stairs, its posts. */
    static final long WALK_TICKS = 100;
    /** Blocks of a tower or a gatehouse laid each time the cartographer is at its foot. */
    static final int PIECE_BLOCKS = 4;

    private record Walk(long at, WallWalk walk) {
    }

    private final ServerLevel level;
    private final LevelFootpaths footpaths;
    private final Map<VillageId, List<Position>> bridges = new HashMap<>();
    private final Map<VillageId, Long> plannedAt = new HashMap<>();
    private final Map<VillageId, Long> lookedAt = new HashMap<>();
    private final Map<VillageId, Boolean> hasWork = new HashMap<>();
    private final Map<VillageId, List<Position>> walls = new HashMap<>();
    /** The whole ring of each village, gateways included: what its wall plan is drawn on. */
    private final Map<VillageId, List<Position>> rings = new HashMap<>();
    private final Map<VillageId, WallPlan> plans = new HashMap<>();
    private final Map<VillageId, List<WallPlan.Stair>> stairs = new HashMap<>();
    private final Map<VillageId, List<WallPlan.Battlement>> battlements = new HashMap<>();
    /**
     * Debug: the style a village's wall is drawn in whatever its level ({@link #raiseNow}), till
     * it is lifted or the server stops.
     */
    private final Map<VillageId, Walls.Style> forced = new HashMap<>();
    /** Debug, while {@link #raiseNow} or {@link #razeNow} runs: nothing is paid, nothing given back, nobody asked. */
    private boolean free;
    /** The walk on each village's wall, as last looked at. */
    private final Map<VillageId, Walk> walks = new HashMap<>();
    /** Spots not to be tried before a time (nobody could get there, or someone stood in the way). */
    private final Map<VillageId, Map<Position, Long>> notBefore = new HashMap<>();
    /** One gate for each gap of the village's ring: where its main street leads. */
    private final Map<VillageId, List<Position>> gates = new HashMap<>();
    /** How many guards a village has to watch its wall's gateways: unlimited until wired by {@link #guardedBy}. */
    private Function<Village, Integer> guardsFor = village -> Integer.MAX_VALUE;
    /** The ring's columns no way crosses: the main street never runs over them. */
    private final Map<VillageId, List<Position>> closed = new HashMap<>();
    private final LevelStreets streets;
    private final StreetsSavedData paved;
    private final Map<VillageId, Long> outlinedAt = new HashMap<>();
    /** Villages whose first wall (round the town hall) was looked at this run. */
    private final Set<VillageId> legacyChecked = new HashSet<>();
    private final WallsSavedData built;
    /** Saves a village whose stock changed (material back from a column taken down). */
    private final Consumer<Village> villages;
    /** Whether a need of the village asks for a work now (its wall, bridges); everything, till someone says. */
    private BiPredicate<Village, VillageWork> ordered = (village, work) -> true;
    /** The blueprints of the wall's towers and gatehouses; none, and so none raised, till {@link #withPieces}. */
    private TemplateBlueprints blueprints;
    private LevelConstruction construction;
    private Supplier<MaterialCosts> costs = () -> MaterialCosts.NONE;
    /** The towers and gatehouses of each village's wall, drawn with its plan. */
    private final Map<VillageId, List<WallPiece>> pieces = new HashMap<>();
    /** How far along its steps each piece being raised is known to be done. */
    private final Map<VillageId, Map<WallPiece, Integer>> cursors = new HashMap<>();
    /** The steps of each piece's blueprint, in the order they are laid. */
    private final Map<com.devscafe.citymustgrow.api.ResourceId, List<Placement>> steps = new HashMap<>();

    public LevelCartography(ServerLevel level) {
        this(level, village -> { });
    }

    public LevelCartography(ServerLevel level, Consumer<Village> villages) {
        this.level = level;
        this.footpaths = new LevelFootpaths(level);
        this.built = level.getDataStorage().computeIfAbsent(WallsSavedData.TYPE);
        this.villages = villages;
        this.streets = new LevelStreets(level, footpaths);
        this.paved = StreetsSavedData.of(level);
    }

    /** The village's main street, planned to its gates ({@link LevelStreets#streetOf}). */
    List<Position> streetOf(Village village) {
        return streets.streetOf(village, () -> {
            wallOf(village);
            return gates.getOrDefault(village.id(), List.of());
        }, () -> {
            wallOf(village);
            return closed.getOrDefault(village.id(), List.of());
        }, () -> stairsOf(village).stream().flatMap(stair -> stair.cells().stream()).toList());
    }

    /** The building of {@code removable} in the way of the village's main street, if one alone is ({@link LevelStreets#inTheWay}). */
    public Optional<Lot> inTheStreetsWay(Village village, List<Lot> removable) {
        wallOf(village);
        return streets.inTheWay(village, removable, gates.getOrDefault(village.id(), List.of()),
                closed.getOrDefault(village.id(), List.of()));
    }

    /** A building came down on {@code freed}: the main street, planned again, is trodden across it at once ({@link LevelStreets#tread}). */
    public int openStreetOver(Village village, Lot freed) {
        return streets.tread(streetOf(village), freed);
    }

    /** Blocks of the main street the village's level calls for that are still to pave. */
    public int streetsMissing(Village village) {
        if (LevelStreets.pavingOf(village).isEmpty() || !level.getGameRules().get(GameRules.MOB_GRIEFING)) {
            return 0;
        }
        return streets.missing(village, streetOf(village));
    }

    /**
     * The wall, the bridges and the main street are answers of the village's needs
     * ({@link VillageWork#WALL}, {@link VillageWork#BRIDGES}, {@link VillageWork#STREETS}): the cartographer lays them only while {@code ordered} says a need
     * asks for them.
     */
    public LevelCartography orderedBy(BiPredicate<Village, VillageWork> ordered) {
        this.ordered = ordered;
        return this;
    }

    /**
     * How many guards a village has to watch its wall's gateways ("muralhas e guardas"): the
     * village opens only as many of its cardinal gateways as that allows ({@link Walls#gatesAllowed}),
     * narrower and fewer breaches for a village short of guards, and each gets its sentinel
     * ({@code GateDuty}, wired at the defense). Unlimited until this is called.
     */
    public LevelCartography guardedBy(Function<Village, Integer> guardsFor) {
        this.guardsFor = guardsFor;
        return this;
    }

    /** The gaps of the village's wall ({@link Streets#gates}): where its ways cross it, and the gateways cut on its axes (RP.6). */
    public List<Position> gatesOf(Village village) {
        wallOf(village);
        return gates.getOrDefault(village.id(), List.of());
    }

    /**
     * The wall of whole blocks has its towers and gatehouses ({@link WallPieces}), drawn from
     * {@code blueprints} and paid for at the prices of {@code costs}. Without them the wall is
     * columns and stairs only.
     */
    public LevelCartography withPieces(TemplateBlueprints blueprints, Supplier<MaterialCosts> costs) {
        this.blueprints = blueprints;
        this.construction = new LevelConstruction(level, blueprints);
        this.costs = costs;
        return this;
    }

    /** Columns of bridge deck the village's footpaths still need over water. */
    public int bridgesMissing(Village village) {
        return (int) bridgesOf(village).stream().map(LevelCartography::pos).filter(footpaths::isOpenWater).count();
    }

    /**
     * The village's wall columns (gateways left out), round the whole village; drawn again now and
     * then, and then the columns it built that the wall no longer runs along (the village grew past
     * them, or the first wall boxed in the town hall) are taken down, their material back in stock.
     */
    List<Position> wallOf(Village village) {
        long now = level.getGameTime();
        var last = outlinedAt.get(village.id());
        if (last == null || now - last >= OUTLINE_EVERY || now < last) {
            outlinedAt.put(village.id(), now);
            var points = VillageOutline.points(level, village);
            // RP.6: the gates are where the village's ways cross the ring; only a village with
            // fewer than two such crossings gets gateways cut on the axes through its center.
            var whole = Walls.outline(points, village.site().center(), false);
            // A gatehouse's passage is a way through, paved or not.
            var passages = started(village).stream().flatMap(piece -> piece.passage().stream())
                    .filter(column -> !onAxis(column, village.site().center())).collect(java.util.stream.Collectors.toSet());
            var crossed = whole.stream().filter(column -> isCrossed(column) || passages.contains(column)).toList();
            var wall = crossed.size() >= MIN_WAY_GATES ? whole
                    : Walls.outline(points, village.site().center(), Walls.gatesAllowed(guardsFor.apply(village)));
            walls.put(village.id(), wall);
            rings.put(village.id(), whole);
            plans.remove(village.id());
            stairs.remove(village.id());
            battlements.remove(village.id());
            cursors.remove(village.id()); // its pieces are looked over again: a block knocked out is put back
            // Its gates: the gaps of the ring (the gateways cut on the axes) and where its ways cross it.
            var standing = Set.copyOf(wall);
            var open = Set.copyOf(crossed);
            closed.put(village.id(), wall.stream().filter(column -> !open.contains(column)).toList());
            gates.put(village.id(), Streets.gates(Stream.concat(crossed.stream(),
                    whole.stream().filter(column -> !standing.contains(column))).toList()));
            // What stays: the ring's columns and the stairs up to it.
            var kept = new HashSet<>(wall);
            planOf(village).ifPresent(plan -> {
                stairs.getOrDefault(village.id(), List.of()).forEach(stair -> kept.addAll(stair.cells()));
                battlements.getOrDefault(village.id(), List.of()).forEach(piece -> kept.add(piece.cell()));
            });
            if (!wall.isEmpty() && takeDownLeftovers(village, kept)) {
                villages.accept(village);
            }
        }
        return walls.getOrDefault(village.id(), List.of());
    }

    /**
     * What of the village's ring is built, how high, and its stairs ({@link WallPlan}), in the
     * style of its level; drawn with the ring, and again when the village's level changes its
     * style. Empty for a village too young for a wall.
     */
    Optional<WallPlan> planOf(Village village) {
        var style = styleOf(village);
        if (style.isEmpty()) {
            return Optional.empty();
        }
        wallOf(village);
        var drawn = plans.get(village.id());
        if (drawn != null && drawn.style() == style.get()) {
            return Optional.of(drawn);
        }
        var whole = rings.getOrDefault(village.id(), List.of());
        var standing = Set.copyOf(walls.getOrDefault(village.id(), List.of()));
        var mine = ours(village);
        var interior = Walls.interior(whole);
        // The ring's columns a piece started stands on are its own.
        var started = blueprints != null ? started(village) : List.<WallPiece>of();
        var ring = new HashMap<Position, WallPlan.Column>();
        whole.forEach(column -> ring.put(column, started.stream().filter(piece -> piece.line().contains(column)).findFirst()
                .map(piece -> new WallPlan.Column(piece.floor(), WallPlan.Ground.TOWER))
                .orElseGet(() -> look(column, mine, !standing.contains(column)))));
        var designed = List.<WallPiece>of();
        if (blueprints != null) {
            var lots = village.plan().lots();
            designed = WallPieces.plan(new WallPieces.Ring(whole, ring, interior, (x, z) -> groundAt(new Position(x, 0, z)),
                            (x, z) -> lots.stream().anyMatch(lot -> x >= lot.origin().x() && x <= lot.maxX()
                                    && z >= lot.origin().z() && z <= lot.maxZ())),
                    style.get(), village.site().landscape(), WallPieces.seed(village.id()), started);
            // A piece the wall no longer runs through, or of another stone, comes down; its columns are the wall's again.
            // One the world is not loaded under keeps them till it can come down (the ring is drawn again now and then).
            for (var piece : started) {
                if (!designed.contains(piece) && takeDown(village, piece)) {
                    piece.line().stream().filter(ring::containsKey)
                            .forEach(column -> ring.put(column, look(column, mine, !standing.contains(column))));
                }
            }
        }
        var plan = WallPlan.of(ring, style.get());
        plans.put(village.id(), plan);
        pieces.put(village.id(), designed);
        // The stairs keep off the pieces started; one not started yet takes down the steps in its way when it is.
        var onPieces = designed.stream().filter(piece -> isStarted(village, piece)).toList();
        stairs.put(village.id(), plan.stairs((x, z) -> interior.test(x, z) && onPieces.stream().noneMatch(piece -> piece.covers(x, z)),
                (x, z) -> floorAt(new Position(x, 0, z), mine)));
        // The battlements on its outer side, off the towers and gatehouses (they have their own).
        var pieceCells = designed;
        battlements.put(village.id(), plan.battlements(interior).stream()
                .filter(piece -> pieceCells.stream().noneMatch(found -> found.covers(piece.cell().x(), piece.cell().z())))
                .toList());
        if (plan.waterColumns() > 0) {
            CityMustGrow.LOG.debug("{}: {} of the ring's {} columns are water, left open; {} to wall in {} stretches",
                    village.name(), plan.waterColumns(), whole.size(), plan.columns().size(), plan.stretches().size());
        }
        return Optional.of(plan);
    }

    /** The towers and gatehouses of the village's wall, standing or to raise, drawn with its plan ({@link WallPieces}). */
    public List<WallPiece> piecesOf(Village village) {
        return planOf(village).map(plan -> pieces.getOrDefault(village.id(), List.<WallPiece>of())).orElse(List.of());
    }

    /** The pieces the village started (paid for, and raised or being raised). */
    private List<WallPiece> started(Village village) {
        return built.pieces(village.id()).stream()
                .flatMap(saved -> StructureRecipe.read(saved.recipe()).flatMap(recipe -> WallPiece.of(recipe, saved.center(),
                        saved.rotation(), saved.floor())).stream())
                .toList();
    }

    private boolean isStarted(Village village, WallPiece piece) {
        return built.pieces(village.id()).contains(saved(piece));
    }

    private static WallsSavedData.Piece saved(WallPiece piece) {
        return new WallsSavedData.Piece(piece.recipe().id(), piece.center(), piece.rotation(), piece.floor());
    }

    /** Whether the column is in a gateway cut on the cardinal lines through the village's center. */
    private static boolean onAxis(Position column, Position center) {
        return Math.abs(column.x() - center.x()) <= Walls.GATE_WIDTH / 2 || Math.abs(column.z() - center.z()) <= Walls.GATE_WIDTH / 2;
    }

    /**
     * The floor of a column a piece could stand over: the first free block over natural ground, a
     * path or a paving (a gatehouse stands over the way through it); {@link Integer#MIN_VALUE} over
     * water, a tree, a roof, or where the world is not loaded.
     */
    private int groundAt(Position cell) {
        var base = new BlockPos(cell.x(), level.getMinY(), cell.z());
        if (!level.isLoaded(base)) {
            return Integer.MIN_VALUE;
        }
        var spot = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base);
        var ground = spot.below();
        var state = level.getBlockState(ground);
        if (!level.getFluidState(ground).isEmpty()) {
            return Integer.MIN_VALUE;
        }
        boolean way = state.is(Blocks.DIRT_PATH) || StreetsSavedData.isPaving(state);
        return way || isFirmGround(ground) ? spot.getY() : Integer.MIN_VALUE;
    }

    /** The steps of a piece's blueprint in the order they are laid; empty if it cannot be read. */
    private Optional<Map.Entry<TemplateBlueprints.Loaded, List<Placement>>> stepsOf(WallPiece piece) {
        if (blueprints == null) {
            return Optional.empty();
        }
        return blueprints.find(piece.recipe().id()).map(loaded -> Map.entry(loaded,
                steps.computeIfAbsent(piece.recipe().id(), id -> BuildOrder.steps(loaded.blueprint()))));
    }

    private static Position placed(WallPiece piece, TemplateBlueprints.Loaded loaded, Placement step) {
        return Orientation.place(piece.lot(), loaded.blueprint(), piece.rotation(), step);
    }

    /**
     * The index of the first step of the piece still to lay, from where it was known to be done
     * (looked over again when the ring is drawn again); empty once the piece stands whole.
     */
    private java.util.OptionalInt pendingStep(Village village, WallPiece piece) {
        var found = stepsOf(piece);
        if (found.isEmpty()) {
            return java.util.OptionalInt.empty();
        }
        var loaded = found.get().getKey();
        var all = found.get().getValue();
        var known = cursors.computeIfAbsent(village.id(), id -> new HashMap<>());
        int at = known.getOrDefault(piece, 0);
        while (at < all.size() && !construction.pending(placed(piece, loaded, all.get(at)), loaded.blueprint(), all.get(at),
                piece.rotation())) {
            at++;
        }
        known.put(piece, at);
        return at < all.size() ? java.util.OptionalInt.of(at) : java.util.OptionalInt.empty();
    }

    /** Whether a piece the village started is not yet whole. */
    private boolean raising(Village village) {
        return piecesOf(village).stream().anyMatch(piece -> isStarted(village, piece) && pendingStep(village, piece).isPresent());
    }

    /**
     * Where the cartographer goes to raise a piece of the wall: the foot of the nearest one it
     * started and has not finished; else, once nothing of the wall itself is left to lay
     * ({@code wallLeft} false), of the nearest it can pay for whole.
     */
    private Optional<BlockPos> pieceSpot(Village village, boolean wallLeft, Comparator<BlockPos> nearest) {
        var all = piecesOf(village);
        var going = all.stream().filter(piece -> isStarted(village, piece) && pendingStep(village, piece).isPresent())
                .map(piece -> pos(piece.foot())).filter(at -> !waiting(village, at)).min(nearest);
        if (going.isPresent() || wallLeft) {
            return going;
        }
        var groups = new LevelItemGroups();
        return all.stream().filter(piece -> !isStarted(village, piece))
                .filter(piece -> stepsOf(piece).map(found -> Payment.canPay(village.stockpile(),
                        costs.get().costOf(found.getKey().blueprint().bill()), groups)).orElse(false))
                .map(piece -> pos(piece.foot())).filter(at -> !waiting(village, at)).min(nearest);
    }

    /**
     * Raises the piece whose foot is {@code at} a little: started (paid for whole, the wall's own
     * columns and steps on its ground taken down, their material back) if it was not, then the next
     * {@link #PIECE_BLOCKS} blocks of it. False if nothing was done (it cannot be paid for yet).
     */
    private boolean raisePiece(Village village, WallPiece piece, int blocks) {
        var found = stepsOf(piece);
        if (found.isEmpty()) {
            return false;
        }
        var loaded = found.get().getKey();
        boolean began = false;
        if (!isStarted(village, piece)) {
            var cost = costs.get().costOf(loaded.blueprint().bill());
            if (!free && !Payment.tryPay(village.stockpile(), cost, new LevelItemGroups())) {
                notBefore.computeIfAbsent(village.id(), id -> new HashMap<>()).put(piece.foot(), level.getGameTime() + STAND_CLEAR_TICKS);
                return false;
            }
            for (var column : built.columns(village.id())) {
                if (piece.covers(column.x(), column.z()) && level.isLoaded(pos(column))) {
                    takeDown(village, pos(column));
                    built.remove(village.id(), column);
                }
            }
            built.addPiece(village.id(), saved(piece));
            // Drawn again: the ring's columns under it are its own now, and the stairs keep off it.
            plans.remove(village.id());
            stairs.remove(village.id());
            battlements.remove(village.id());
            walks.remove(village.id());
            began = true;
            CityMustGrow.LOG.info("{}: started a {} across its wall at {}", village.name(), piece.recipe().type(), piece.center());
        }
        var all = found.get().getValue();
        int laid = 0;
        while (laid < blocks) {
            var step = pendingStep(village, piece);
            if (step.isEmpty()) {
                break;
            }
            var placement = all.get(step.getAsInt());
            var result = construction.place(placed(piece, loaded, placement), loaded.blueprint(), placement, piece.rotation());
            if (result == com.devscafe.citymustgrow.core.building.ConstructionWorld.Result.UNLOADED) {
                break;
            }
            cursors.get(village.id()).put(piece, step.getAsInt() + 1);
            if (result == com.devscafe.citymustgrow.core.building.ConstructionWorld.Result.PLACED) {
                laid++;
            }
        }
        return began || laid > 0;
    }

    /**
     * Takes down what of the piece still stands as it was laid (a block someone changed since is
     * left) and forgets it; its material is back in stock, and so is that of the blocks paid for
     * and never laid (a piece taken down half raised). What hangs on its body goes first and
     * nothing falls to the ground as an item; the ground it stood in is soil again, for the wall
     * (or another piece) to stand on. False, and nothing done, where the world is not loaded all
     * under it: it is taken down when it is.
     */
    private boolean takeDown(Village village, WallPiece piece) {
        if (!isLoadedUnder(piece)) {
            return false;
        }
        var unlaid = pendingStep(village, piece);
        stepsOf(piece).ifPresent(found -> {
            var loaded = found.getKey();
            var blueprint = loaded.blueprint();
            var all = found.getValue();
            var neverLaid = unlaid.isPresent() ? new HashSet<>(all.subList(unlaid.getAsInt(), all.size())) : Set.<Placement>of();
            java.util.function.Predicate<Placement> stands = placement -> {
                var at = pos(placed(piece, loaded, placement));
                var laid = LevelConstruction.turned(loaded.palette().get(placement.state()), piece.rotation());
                return level.getBlockState(at).is(laid.getBlock());
            };
            // Looked at whole before anything comes out: taking a block out may take its other half with it (a door).
            var standing = blueprint.placements().stream().filter(placement -> placement.kind().builds()).filter(stands)
                    .sorted(Comparator.comparing((Placement placement) -> placement.kind() != Placement.Kind.DETAIL)
                            .thenComparing(Comparator.comparingInt(Placement::y).reversed()))
                    .toList();
            var back = new java.util.ArrayList<>(standing);
            blueprint.placements().stream().filter(placement -> placement.kind().builds() && neverLaid.contains(placement))
                    .filter(placement -> !stands.test(placement)).forEach(back::add);
            for (var placement : standing) {
                var at = pos(placed(piece, loaded, placement));
                boolean detail = placement.kind() == Placement.Kind.DETAIL;
                var left = at.getY() < piece.floor() ? Blocks.DIRT.defaultBlockState() : Blocks.AIR.defaultBlockState();
                // A detail goes out on its own, its neighbours not told: none of them pops out as an item.
                level.setBlock(at, left, detail ? Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE : Block.UPDATE_ALL);
            }
            if (!free) {
                back.stream().map(placement -> blueprint.items().get(placement.state())).filter(java.util.Objects::nonNull)
                        .forEach(item -> village.stockpile().deposit(item, 1));
            }
        });
        built.removePiece(village.id(), saved(piece));
        if (!free) {
            villages.accept(village);
        }
        var known = cursors.get(village.id());
        if (known != null) {
            known.remove(piece);
        }
        CityMustGrow.LOG.info("{}: took down the {} across its wall at {}", village.name(), piece.recipe().type(), piece.center());
        return true;
    }

    /** Whether the world is loaded all under the piece. */
    private boolean isLoadedUnder(WallPiece piece) {
        var lot = piece.lot();
        for (int x = lot.origin().x(); ; x = Math.min(x + 16, lot.maxX())) {
            for (int z = lot.origin().z(); ; z = Math.min(z + 16, lot.maxZ())) {
                if (!level.isLoaded(new BlockPos(x, lot.origin().y(), z))) {
                    return false;
                }
                if (z == lot.maxZ()) {
                    break;
                }
            }
            if (x == lot.maxX()) {
                return true;
            }
        }
    }

    /** The style of the village's wall, unless a debug command set another ({@link #wallStyleOf}). */
    private Optional<Walls.Style> styleOf(Village village) {
        var set = forced.get(village.id());
        return set != null ? Optional.of(set) : wallStyleOf(village);
    }

    /**
     * The style the village raises its wall in: that of the highest level it reached, so a village
     * that fell keeps its wall as it was raised (decision historia-das-vilas §4).
     */
    static Optional<Walls.Style> wallStyleOf(Village village) {
        return Walls.styleFor(VillageLevel.peak(village));
    }

    /** What {@link #raiseNow} did: {@code pieces}, the towers and gatehouses raised across it. */
    public record Raised(Optional<Walls.Style> style, int columns, int steps, int battlements, int left, int water, int pieces) {
    }

    /**
     * Debug: the village's whole wall and its stairs, raised at once and for nothing, as its
     * builder would raise them. {@code asLevel}: in the style of a village of that level, and the
     * wall keeps that style whatever the village's level till {@link #razeNow} or another call
     * lifts it; empty: in the style of its own level. What stood is taken down first (a wall is not
     * rebuilt weaker over a stronger one), nothing given back. A column somebody stands in is left
     * ({@link Raised#left}). An empty style: a village of that level has no wall.
     */
    public Raised raiseNow(Village village, java.util.OptionalInt asLevel) {
        var style = asLevel.isPresent() ? Walls.styleFor(asLevel.getAsInt()) : wallStyleOf(village);
        if (style.isEmpty()) {
            return new Raised(Optional.empty(), 0, 0, 0, 0, 0, 0);
        }
        free = true;
        try {
            clear(village);
            if (asLevel.isPresent()) {
                forced.put(village.id(), style.get());
            }
            var plan = planOf(village).orElseThrow();
            int columns = 0;
            int steps = 0;
            int battlementsHung = 0;
            // The columns, then the stairs up to them; again while something more was laid (a
            // column takes the place of what stood in its way).
            for (int pass = 0; pass < 3; pass++) {
                var mine = ours(village);
                int before = columns + steps + battlementsHung;
                for (var column : plan.columns()) {
                    var spot = wallSpot(column, plan, mine);
                    if (spot.isPresent() && build(village, position(spot.get()))) {
                        columns++;
                    }
                }
                var stood = ours(village);
                for (var stair : stairsOf(village)) {
                    for (int step = 1; step <= stair.steps(); step++) {
                        var spot = stairSpot(stair, step, plan, stood);
                        if (spot.isPresent() && build(village, position(spot.get()))) {
                            steps++;
                        }
                    }
                }
                var hung = ours(village);
                for (var piece : battlementsOf(village)) {
                    var spot = battlementSpot(piece, plan, hung);
                    if (spot.isPresent() && build(village, position(spot.get()))) {
                        battlementsHung++;
                    }
                }
                if (columns + steps + battlementsHung == before) {
                    break;
                }
            }
            // Then its towers and gatehouses, whole.
            int raised = 0;
            for (var piece : List.copyOf(piecesOf(village))) {
                if (raisePiece(village, piece, Integer.MAX_VALUE)) {
                    raised++;
                }
            }
            var after = planOf(village).orElseThrow();
            var mine = ours(village);
            int left = (int) after.columns().stream().filter(column -> wallSpot(column, after, mine).isPresent()).count();
            notBefore.remove(village.id());
            return new Raised(style, columns, steps, battlementsHung, left, plan.waterColumns(), raised);
        } finally {
            free = false;
        }
    }

    /**
     * Debug: every column of wall and step of stairs the village built is taken down, nothing
     * given back, and its wall is of its own level's style again. Its builder raises it anew if a
     * need asks for a wall. How many columns came down.
     */
    public int razeNow(Village village) {
        free = true;
        try {
            return clear(village);
        } finally {
            free = false;
        }
    }

    /** Takes down all the village built and forgets what was drawn for it, so it is drawn anew. */
    private int clear(Village village) {
        int down = 0;
        for (var column : built.columns(village.id())) {
            if (level.isLoaded(pos(column))) {
                takeDown(village, pos(column));
                built.remove(village.id(), column);
                down++;
            }
        }
        if (blueprints != null) {
            for (var piece : started(village)) {
                takeDown(village, piece);
            }
        }
        pieces.remove(village.id());
        cursors.remove(village.id());
        forced.remove(village.id());
        outlinedAt.remove(village.id());
        plans.remove(village.id());
        stairs.remove(village.id());
        battlements.remove(village.id());
        walks.remove(village.id());
        notBefore.remove(village.id());
        lookedAt.remove(village.id());
        return down;
    }

    /**
     * {@code wall plan}: what the village's wall is to be, and how far along it is, in a line.
     */
    public String wallReport(Village village) {
        var plan = planOf(village);
        if (plan.isEmpty()) {
            return "no wall at level " + VillageLevel.peak(village);
        }
        var setByDebug = forced.containsKey(village.id()) ? " (set by debug, whatever its level)" : "";
        var mine = ours(village);
        long toBuild = plan.get().columns().stream().filter(column -> wallSpot(column, plan.get(), mine).isPresent()).count();
        var steps = stairsOf(village);
        var drawn = piecesOf(village);
        long towers = drawn.stream().filter(piece -> piece.kind() == WallPiece.Kind.TOWER).count();
        long raised = drawn.stream().filter(piece -> isStarted(village, piece) && pendingStep(village, piece).isEmpty()).count();
        long toHang = battlementsOf(village).stream().filter(piece -> battlementSpot(piece, plan.get(), mine).isPresent()).count();
        return ("%s wall, ring of %d columns: %d to wall in %d stretches (%d still to build), %d water left open, %d stairs,"
                + " %d of battlements (%d still to hang), %d posts for archers on the walk, %d towers and %d gatehouses (%d raised)%s")
                .formatted(plan.get().style().name().toLowerCase(java.util.Locale.ROOT) + setByDebug,
                        rings.getOrDefault(village.id(), List.of()).size(), plan.get().columns().size(),
                        plan.get().stretches().size(), toBuild, plan.get().waterColumns(), steps.size(),
                        battlementsOf(village).size(), toHang,
                        surveyWalk(village).posts().size(), towers, drawn.size() - towers, raised,
                        plan.get().shutByNature() ? "; water all round, nothing to wall" : "");
    }

    /**
     * The walk on the village's wall, for its defense: the posts its archers stand on and the way
     * up to each ({@link WallPosts}); none for a palisade, nor before a flight of stairs is built.
     * Looked at again every {@link #WALK_TICKS}.
     */
    public WallWalk walkOf(Village village) {
        long now = level.getGameTime();
        var known = walks.get(village.id());
        if (known != null && now >= known.at() && now - known.at() < WALK_TICKS) {
            return known.walk();
        }
        var walk = surveyWalk(village);
        walks.put(village.id(), new Walk(now, walk));
        return walk;
    }

    private WallWalk surveyWalk(Village village) {
        var plan = planOf(village);
        if (plan.isEmpty() || !plan.get().style().walkable()) {
            return WallWalk.NONE;
        }
        var mine = ours(village);
        // The columns that stand in the style of the level, with room for someone on top.
        var tops = new HashMap<Position, Integer>();
        for (var column : plan.get().columns()) {
            var own = mine.get(column);
            if (own == null || !level.isLoaded(own) || !isWallBlock(level.getBlockState(own))
                    || rank(level.getBlockState(own)) < plan.get().style().ordinal()) {
                continue;
            }
            var top = own.above(standing(own));
            if (replaceable(top) && replaceable(top.above())) {
                tops.put(column, top.getY());
            }
        }
        var climbable = stairsOf(village).stream().filter(stair -> isClimbable(stair, tops)).toList();
        var posts = WallPosts.of(tops, climbable);
        if (posts.posts().isEmpty()) {
            return WallWalk.NONE;
        }
        var ways = new HashMap<Position, WallWalk.WayUp>();
        for (var post : posts.posts()) {
            var stair = post.stair();
            var before = stair.cell(stair.steps() + 1);
            var foot = new Position(before.x(), level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, before.x(), before.z()),
                    before.z());
            var head = new Position(stair.wall().x(), tops.get(stair.wall()), stair.wall().z());
            ways.put(post.at(), new WallWalk.WayUp(foot, head));
        }
        var way = new HashSet<Position>();
        posts.reached().forEach((column, top) -> way.add(new Position(column.x(), top, column.z())));
        for (var stair : climbable) {
            int top = tops.get(stair.wall());
            for (int step = 1; step <= stair.steps(); step++) {
                var cell = stair.cell(step);
                way.add(new Position(cell.x(), top - step, cell.z()));
            }
        }
        return new WallWalk(ways, way);
    }

    /** Whether every step of the flight is laid, up to a column that stands, with room to go up. */
    private boolean isClimbable(WallPlan.Stair stair, Map<Position, Integer> tops) {
        var top = tops.get(stair.wall());
        if (top == null) {
            return false;
        }
        for (int step = 1; step <= stair.steps(); step++) {
            var cell = stair.cell(step);
            var block = new BlockPos(cell.x(), top - step, cell.z());
            var state = level.getBlockState(block);
            if (!(state.is(Blocks.COBBLESTONE_STAIRS) || state.is(Blocks.STONE_BRICK_STAIRS))
                    || !replaceable(block.above()) || !replaceable(block.above(2))) {
                return false;
            }
        }
        return true;
    }

    /** The stairs up to the village's wall (none for a palisade). */
    public List<WallPlan.Stair> stairsOf(Village village) {
        return planOf(village).map(plan -> stairs.getOrDefault(village.id(), List.<WallPlan.Stair>of())).orElse(List.of());
    }

    /** The battlements hung on the outer side of the village's wall (none for a palisade). */
    public List<WallPlan.Battlement> battlementsOf(Village village) {
        return planOf(village).map(plan -> battlements.getOrDefault(village.id(), List.<WallPlan.Battlement>of()))
                .orElse(List.of());
    }

    /** The bottom block of each column the village built (wall, stairs or battlements), by its column (y 0). */
    private Map<Position, BlockPos> ours(Village village) {
        var mine = new HashMap<Position, BlockPos>();
        built.columns(village.id()).forEach(bottom -> mine.put(new Position(bottom.x(), 0, bottom.z()), pos(bottom)));
        return mine;
    }

    /** What the ring finds at {@code column}: its floor, and whether a column can stand there. */
    private WallPlan.Column look(Position column, Map<Position, BlockPos> mine, boolean gateway) {
        var base = new BlockPos(column.x(), level.getMinY(), column.z());
        if (!level.isLoaded(base)) {
            return new WallPlan.Column(0, WallPlan.Ground.UNKNOWN);
        }
        var own = mine.get(column);
        if (own != null && isWallBlock(level.getBlockState(own))) {
            return new WallPlan.Column(own.getY(), gateway ? WallPlan.Ground.WAY : WallPlan.Ground.LAND);
        }
        var spot = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base);
        var ground = spot.below();
        if (gateway || isCrossed(column)) {
            return new WallPlan.Column(spot.getY(), WallPlan.Ground.WAY);
        }
        if (!level.getFluidState(ground).isEmpty()) {
            return new WallPlan.Column(spot.getY(), WallPlan.Ground.WATER);
        }
        return new WallPlan.Column(spot.getY(), isFirmGround(ground) ? WallPlan.Ground.LAND : WallPlan.Ground.BLOCKED);
    }

    /** The floor of a cell a step of the stairs could stand on, or {@link Integer#MIN_VALUE}. */
    private int floorAt(Position cell, Map<Position, BlockPos> mine) {
        var base = new BlockPos(cell.x(), level.getMinY(), cell.z());
        if (!level.isLoaded(base)) {
            return Integer.MIN_VALUE;
        }
        var own = mine.get(cell);
        if (own != null && isWallBlock(level.getBlockState(own))) {
            return own.getY();
        }
        var spot = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base);
        return isFirmGround(spot.below()) ? spot.getY() : Integer.MIN_VALUE;
    }

    private boolean isFirmGround(BlockPos ground) {
        return isNaturalGround(ground) && level.getFluidState(ground).isEmpty()
                && level.getBlockState(ground).isFaceSturdy(level, ground, Direction.UP);
    }

    /**
     * Nobody could get to {@code at} (the errand to it ran out of patience): it is left alone for
     * {@link #GIVE_UP_TICKS}, and the cartographer goes on with what it can reach.
     */
    public void giveUp(Village village, Position at) {
        notBefore.computeIfAbsent(village.id(), id -> new HashMap<>()).put(at, level.getGameTime() + GIVE_UP_TICKS);
        lookedAt.remove(village.id());
        CityMustGrow.LOG.info("{}: nobody could get to {} to build there; left for later", village.name(), at);
    }

    private boolean waiting(Village village, BlockPos at) {
        var until = notBefore.getOrDefault(village.id(), Map.of()).get(position(at));
        long now = level.getGameTime();
        return until != null && now < until && until - now <= GIVE_UP_TICKS;
    }

    /** Whether a way runs across the ring's column (a footpath, the paved street): it is a gate. */
    private boolean isCrossed(Position column) {
        var base = new BlockPos(column.x(), level.getMinY(), column.z());
        if (!level.isLoaded(base)) {
            return false;
        }
        var top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base).below();
        var state = level.getBlockState(top);
        return state.is(Blocks.DIRT_PATH) || paved.isStreet(top) && StreetsSavedData.isPaving(state);
    }

    private boolean takeDownLeftovers(Village village, Set<Position> wall) {
        boolean refunded = false;
        for (var column : built.columns(village.id())) {
            if (!wall.contains(new Position(column.x(), 0, column.z())) && level.isLoaded(pos(column))) {
                refunded |= takeDown(village, pos(column));
                built.remove(village.id(), column);
            }
        }
        if (legacyChecked.add(village.id())) {
            for (var column : Walls.legacyRing(village.plan().lots(), village.site().center())) {
                if (wall.contains(column)) {
                    continue;
                }
                var base = new BlockPos(column.x(), level.getMinY(), column.z());
                if (!level.isLoaded(base)) {
                    continue;
                }
                var top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base).below();
                var bottom = top;
                while (isThinWall(level.getBlockState(bottom.below()))) {
                    bottom = bottom.below();
                }
                if (isThinWall(level.getBlockState(bottom)) && isNaturalGround(bottom.below())) {
                    refunded |= takeDown(village, bottom);
                }
            }
        }
        return refunded;
    }

    /** Takes down the wall column standing on {@code bottom}, its material back in stock. */
    private boolean takeDown(Village village, BlockPos bottom) {
        boolean refunded = false;
        for (var at = bottom; isWallBlock(level.getBlockState(at)); at = at.above()) {
            var state = level.getBlockState(at);
            var item = state.is(Blocks.OAK_FENCE) || state.is(Blocks.OAK_LOG) ? "oak_log"
                    : state.is(Blocks.COBBLESTONE_WALL) || isCobblestone(state) ? "cobblestone" : "stone_bricks";
            // A palisade's stake was cut from its logs: only a fence standing on the ground (the first walls) was a log.
            boolean stake = state.is(Blocks.OAK_FENCE) && !at.equals(bottom);
            if (!free && !stake) {
                village.stockpile().deposit(ResourceId.parse(item), 1);
            }
            level.removeBlock(at, false);
            refunded = true;
        }
        return refunded;
    }

    /**
     * What the village's wall and its stairs are made of. Only asked of the columns the village
     * built ({@link WallsSavedData}): cobblestone anywhere else is someone's house.
     */
    private static boolean isWallBlock(BlockState state) {
        return isThinWall(state) || state.is(Blocks.OAK_LOG) || isCobblestone(state) || isBrick(state);
    }

    /** The blocks of a cobblestone wall: its stone, mossy or not, and its stairs. */
    private static boolean isCobblestone(BlockState state) {
        return state.is(Blocks.COBBLESTONE) || state.is(Blocks.MOSSY_COBBLESTONE) || state.is(Blocks.COBBLESTONE_STAIRS);
    }

    /** The blocks of a brick wall: its stone bricks, mossy, cracked or whole, and its stairs. */
    private static boolean isBrick(BlockState state) {
        return state.is(Blocks.STONE_BRICKS) || state.is(Blocks.MOSSY_STONE_BRICKS) || state.is(Blocks.CRACKED_STONE_BRICKS)
                || state.is(Blocks.STONE_BRICK_STAIRS);
    }

    /** The first walls: a fence, or a wall block, one thick. */
    private static boolean isThinWall(BlockState state) {
        return state.is(Blocks.OAK_FENCE) || state.is(Blocks.COBBLESTONE_WALL) || state.is(Blocks.STONE_BRICK_WALL);
    }

    private boolean isNaturalGround(BlockPos ground) {
        var below = level.getBlockState(ground);
        // Shores are often gravel or clay: a wall that ends at the water stands on them too.
        return (below.is(BlockTags.DIRT) || below.is(BlockTags.SAND) || below.is(BlockTags.BASE_STONE_OVERWORLD)
                || below.is(Blocks.GRAVEL) || below.is(Blocks.CLAY))
                && !below.is(Blocks.DIRT_PATH);
    }

    /** Whether the village has a work the cartographer can do and pay for now (looked at now and then). */
    public boolean hasWork(Village village) {
        long now = level.getGameTime();
        var last = lookedAt.get(village.id());
        if (last == null || now - last >= LOOK_EVERY || now < last) {
            lookedAt.put(village.id(), now);
            hasWork.put(village.id(), next(village, center(village)).isPresent());
        }
        return hasWork.getOrDefault(village.id(), false);
    }

    /**
     * Whether the village's wall is closed: it has built some of it, and no column of the style of
     * its level is left to build where the world is loaded (whatever its stock can pay). A village
     * that rises to a level with a stronger wall has it open again until it is rebuilt.
     */
    public boolean wallClosed(Village village) {
        var plan = planOf(village);
        if (plan.isEmpty()) {
            return false;
        }
        if (plan.get().columns().isEmpty()) {
            // Water all round: there is nothing to wall, and nothing left open.
            return plan.get().shutByNature();
        }
        if (built.columns(village.id()).isEmpty()) {
            return false;
        }
        var mine = ours(village);
        // A tower started and not yet whole leaves a gap where the wall's columns came down for it.
        return plan.get().columns().stream().noneMatch(column -> wallSpot(column, plan.get(), mine).isPresent())
                && !raising(village);
    }

    /** The next block to lay, nearest {@code near}: a bridge's deck first, then the main street, else the wall. */
    public Optional<Position> next(Village village, BlockPos near) {
        if (!VillageLevel.hasTownHall(village) || !level.getGameRules().get(GameRules.MOB_GRIEFING)) {
            return Optional.empty();
        }
        Comparator<BlockPos> nearest = Comparator.comparingDouble((BlockPos at) -> at.distSqr(near))
                .thenComparing(Comparator.naturalOrder());
        if (ordered.test(village, VillageWork.BRIDGES) && Bridges.cost(village.stockpile()).isPresent()) {
            var deck = bridgesOf(village).stream().map(LevelCartography::pos).filter(footpaths::isOpenWater)
                    .filter(at -> !waiting(village, at)).min(nearest);
            if (deck.isPresent()) {
                return deck.map(LevelCartography::position);
            }
        }
        // Drawn first: a village grown past its wall takes the old columns down even with no material.
        wallOf(village);
        if (ordered.test(village, VillageWork.STREETS)) {
            // A column nobody could get to is left for later, or the wall would never be begun.
            var block = streets.next(village, streetOf(village), near, at -> waiting(village, pos(at)));
            if (block.isPresent()) {
                return block;
            }
        }
        var plan = planOf(village);
        if (plan.isEmpty() || !ordered.test(village, VillageWork.WALL)) {
            return Optional.empty();
        }
        var mine = ours(village);
        // The wall first, each stretch's stairs once the column they lead up to stands.
        var left = Stream.concat(
                        plan.get().columns().stream().flatMap(column -> wallSpot(column, plan.get(), mine).stream()),
                        Stream.concat(stairsOf(village).stream().flatMap(stair -> java.util.stream.IntStream.rangeClosed(1,
                                        stair.steps()).boxed().flatMap(step -> stairSpot(stair, step, plan.get(), mine).stream())),
                                battlementsOf(village).stream().flatMap(piece -> battlementSpot(piece, plan.get(), mine).stream())))
                .toList();
        if (Walls.cost(plan.get().style(), village.stockpile()).isPresent()) {
            var spot = left.stream().filter(at -> !waiting(village, at)).min(nearest);
            if (spot.isPresent()) {
                return spot.map(LevelCartography::position);
            }
        }
        // Then its towers and gatehouses: one started is finished first, a new one only once the wall is laid.
        return pieceSpot(village, !left.isEmpty(), nearest).map(LevelCartography::position);
    }

    /**
     * Lays the block at {@code at} if it is still to be laid and the village can pay: a bridge's
     * deck or a column of wall. True if laid (the village must be saved).
     */
    public boolean build(Village village, Position at) {
        if (!free && (!VillageLevel.hasTownHall(village) || !level.getGameRules().get(GameRules.MOB_GRIEFING))) {
            return false;
        }
        var pos = pos(at);
        if (bridgesOf(village).contains(at) && footpaths.isOpenWater(pos)) {
            if (!ordered.test(village, VillageWork.BRIDGES) || !Bridges.pay(village.stockpile())) {
                return false;
            }
            level.setBlockAndUpdate(pos, Blocks.OAK_PLANKS.defaultBlockState());
            return true;
        }
        var street = streetOf(village);
        // A column of the street's works: laid as the street if it is asked for; else it may still be the wall's.
        if (streets.isStreet(village, at) && ordered.test(village, VillageWork.STREETS) && streets.pave(village, street, at)) {
            return true;
        }
        var plan = planOf(village);
        if (plan.isEmpty() || !(free || ordered.test(village, VillageWork.WALL))) {
            return false;
        }
        wallOf(village);
        var piece = piecesOf(village).stream().filter(found -> found.foot().equals(at)).findFirst();
        if (piece.isPresent()) {
            return raisePiece(village, piece.get(), PIECE_BLOCKS);
        }
        var style = plan.get().style();
        var mine = ours(village);
        var column = new Position(at.x(), 0, at.z());
        var battlement = battlementsOf(village).stream().filter(found -> found.cell().equals(column)).findFirst();
        if (battlement.isPresent()) {
            return battlementSpot(battlement.get(), plan.get(), mine).filter(pos::equals).isPresent()
                    && hang(village, battlement.get(), style, mine.get(column));
        }
        var step = stairsOf(village).stream()
                .flatMap(stair -> java.util.stream.IntStream.rangeClosed(1, stair.steps()).boxed()
                        .filter(number -> stair.cell(number).equals(column))
                        .filter(number -> stairSpot(stair, number, plan.get(), mine).filter(pos::equals).isPresent())
                        .map(number -> Map.entry(stair, number)))
                .findFirst();
        // The blocks to lay from the spot up; for a step of the stairs, the last is its stair.
        int height;
        Optional<Direction> facing = Optional.empty();
        if (step.isPresent()) {
            var stair = step.get().getKey();
            height = plan.get().top(stair.wall()).orElseThrow() - step.get().getValue() - pos.getY() + 1;
            facing = Optional.of(Direction.getApproximateNearest(-stair.dx(), 0, -stair.dz()));
        } else {
            if (wallSpot(column, plan.get(), mine).filter(pos::equals).isEmpty()) {
                return false;
            }
            height = wanted(plan.get(), column, pos);
        }
        if (style.walkable() && !level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                new net.minecraft.world.phys.AABB(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, pos.getY() + height,
                        pos.getZ() + 1)).isEmpty()) {
            // Whole blocks on someone would smother them: the column waits for them to move on.
            notBefore.computeIfAbsent(village.id(), id -> new HashMap<>()).put(at, level.getGameTime() + STAND_CLEAR_TICKS);
            return false;
        }
        // A block, an item: a column raised down a slope costs more. One the stock cannot pay yet
        // waits a little, so the cartographer goes on with a column it can pay.
        if (!free && !Walls.pay(style, village.stockpile(), height)) {
            notBefore.computeIfAbsent(village.id(), id -> new HashMap<>()).put(at, level.getGameTime() + STAND_CLEAR_TICKS);
            return false;
        }
        if (isWallBlock(level.getBlockState(pos))) {
            takeDown(village, pos); // RP.6: an older, lower or weaker column is rebuilt; its material back in stock
        }
        // A palisade's column has a stake on top every other column: a fence post cut from its logs.
        int blocks = height + (style == Walls.Style.PALISADE && step.isEmpty() && Walls.stake(at.x(), at.z()) ? 1 : 0);
        for (int up = 0; up < blocks; up++) {
            var place = pos.above(up);
            if (!level.getBlockState(place).isAir()) {
                level.removeBlock(place, false);
            }
            var state = up >= height ? Blocks.OAK_FENCE.defaultBlockState()
                    : wallBlock(style, Walls.weathering(style, place.getX(), place.getY(), place.getZ(), up, height));
            if (facing.isPresent() && up == height - 1) {
                state = stairOf(style).setValue(net.minecraft.world.level.block.StairBlock.FACING, facing.get());
            }
            level.setBlockAndUpdate(place, state);
        }
        for (int up = 0; up < blocks; up++) {
            var place = pos.above(up);
            level.setBlockAndUpdate(place, Block.updateFromNeighbourShapes(level.getBlockState(place), level, place));
        }
        built.add(village.id(), at);
        return true;
    }

    /** A block of the wall of {@code style}, as weathered: logs for a palisade, stone with moss or cracks for the rest. */
    private static BlockState wallBlock(Walls.Style style, Walls.Weathering weathering) {
        return (switch (style) {
            case PALISADE -> Blocks.OAK_LOG;
            case STONE -> weathering == Walls.Weathering.MOSSY ? Blocks.MOSSY_COBBLESTONE : Blocks.COBBLESTONE;
            case BRICK -> switch (weathering) {
                case MOSSY -> Blocks.MOSSY_STONE_BRICKS;
                case CRACKED -> Blocks.CRACKED_STONE_BRICKS;
                case NONE -> Blocks.STONE_BRICKS;
            };
        }).defaultBlockState();
    }

    /** The stair of a wall of whole blocks: its steps, and the corbels of its battlements. */
    private static BlockState stairOf(Walls.Style style) {
        return (style == Walls.Style.STONE ? Blocks.COBBLESTONE_STAIRS : Blocks.STONE_BRICK_STAIRS).defaultBlockState();
    }

    /**
     * Where a piece of the battlements goes, if it is still to be hung: once the column of wall it
     * hangs from stands in the style of the plan, with room for it (air, or what may be built over).
     * One hung at another height, or of a weaker stone, is hung again.
     */
    private Optional<BlockPos> battlementSpot(WallPlan.Battlement piece, WallPlan plan, Map<Position, BlockPos> mine) {
        var cell = piece.cell();
        var spot = new BlockPos(cell.x(), piece.bottom(), cell.z());
        if (!level.isLoaded(spot)) {
            return Optional.empty();
        }
        // The column it hangs from: beside it, or across the corner.
        var wall = new Position(cell.x() + piece.dx(), 0, cell.z() + piece.dz());
        var hangsFrom = piece.corner()
                ? Stream.of(new Position(cell.x() + 1, 0, cell.z() + 1), new Position(cell.x() + 1, 0, cell.z() - 1),
                        new Position(cell.x() - 1, 0, cell.z() + 1), new Position(cell.x() - 1, 0, cell.z() - 1))
                .filter(plan.columns()::contains).toList()
                : List.of(wall);
        boolean stands = hangsFrom.stream().anyMatch(column -> {
            var own = mine.get(column);
            return own != null && wallSpot(column, plan, mine).isEmpty() && isWallBlock(level.getBlockState(own))
                    && rank(level.getBlockState(own)) >= plan.style().ordinal();
        });
        if (!stands) {
            return Optional.empty();
        }
        var own = mine.get(cell);
        if (own != null && isWallBlock(level.getBlockState(own))) {
            boolean done = own.equals(spot) && standing(own) >= piece.blocks()
                    && rank(level.getBlockState(own)) >= plan.style().ordinal();
            return done ? Optional.empty() : Optional.of(spot);
        }
        boolean room = Stream.iterate(spot, at -> at.above()).limit(piece.blocks()).allMatch(this::replaceable);
        return room ? Optional.of(spot) : Optional.empty();
    }

    /**
     * Hangs a piece of the battlements: a corbel (a stair upside down, its back to the wall; a
     * whole block at a corner), the parapet over it and, every other cell, a merlon. Paid a block
     * an item; what was hung here before (lower, or weaker) is taken down first, its stone back.
     */
    private boolean hang(Village village, WallPlan.Battlement piece, Walls.Style style, BlockPos before) {
        var spot = new BlockPos(piece.cell().x(), piece.bottom(), piece.cell().z());
        if (!level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new net.minecraft.world.phys.AABB(spot.getX(),
                spot.getY(), spot.getZ(), spot.getX() + 1, spot.getY() + piece.blocks(), spot.getZ() + 1)).isEmpty()
                || !free && !Walls.pay(style, village.stockpile(), piece.blocks())) {
            notBefore.computeIfAbsent(village.id(), id -> new HashMap<>()).put(position(spot), level.getGameTime() + STAND_CLEAR_TICKS);
            return false;
        }
        if (before != null && isWallBlock(level.getBlockState(before))) {
            takeDown(village, before);
            built.remove(village.id(), position(before));
        }
        var corbel = piece.corner() ? wallBlock(style, Walls.Weathering.NONE)
                : stairOf(style).setValue(net.minecraft.world.level.block.StairBlock.FACING,
                        Direction.getApproximateNearest(piece.dx(), 0, piece.dz()))
                .setValue(net.minecraft.world.level.block.StairBlock.HALF, net.minecraft.world.level.block.state.properties.Half.TOP);
        for (int up = 0; up < piece.blocks(); up++) {
            var place = spot.above(up);
            if (!level.getBlockState(place).isAir()) {
                level.removeBlock(place, false);
            }
            level.setBlockAndUpdate(place, up == 0 ? corbel : wallBlock(style, Walls.Weathering.NONE));
        }
        built.add(village.id(), position(spot));
        return true;
    }

    /** The planned bridge columns of the village, planned again once a day. */
    List<Position> bridgesOf(Village village) {
        long now = level.getGameTime();
        var last = plannedAt.get(village.id());
        if (last == null || now - last >= PLAN_EVERY || now < last) {
            plannedAt.put(village.id(), now);
            bridges.put(village.id(), footpaths.bridges(village));
        }
        return bridges.getOrDefault(village.id(), List.of());
    }

    /**
     * Where the wall's column goes, if the plan has one there still to be built: on firm natural
     * ground (never on a way, a roof, a tree or water), with room for the wall above. A column of
     * ours already standing is done unless it is of a weaker style than the village's level calls
     * for (a fence, or one of the first thin walls, under a wall of whole blocks), or lower than
     * the plan wants it (RP.6: a fence one block below the next lets a mob jump over; a walk must
     * not drop two blocks): then it is rebuilt where it stands.
     */
    private Optional<BlockPos> wallSpot(Position column, WallPlan plan, Map<Position, BlockPos> mine) {
        var base = new BlockPos(column.x(), level.getMinY(), column.z());
        if (plan.top(column).isEmpty() || !level.isLoaded(base)) {
            return Optional.empty();
        }
        var own = mine.get(column);
        if (own != null && isWallBlock(level.getBlockState(own))) {
            int standing = standing(own);
            boolean weaker = rank(level.getBlockState(own)) < plan.style().ordinal();
            int wanted = wanted(plan, column, own);
            boolean room = Stream.iterate(own.above(standing), at -> at.above()).limit(Math.max(0, wanted - standing) + 1L)
                    .allMatch(this::replaceable);
            return (weaker || standing < wanted) && room ? Optional.of(own) : Optional.empty();
        }
        var spot = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base);
        if (!isFirmGround(spot.below())) {
            return Optional.empty();
        }
        int height = wanted(plan, column, spot);
        boolean room = Stream.iterate(spot, at -> at.above()).limit(height + 1L).allMatch(this::replaceable);
        return room ? Optional.of(spot) : Optional.empty();
    }

    /**
     * Where the {@code step}-th step of the stairs goes, if it is still to be built: once the
     * column of wall it leads up to stands, on firm ground no higher than the step itself.
     */
    private Optional<BlockPos> stairSpot(WallPlan.Stair stair, int step, WallPlan plan, Map<Position, BlockPos> mine) {
        var cell = stair.cell(step);
        var base = new BlockPos(cell.x(), level.getMinY(), cell.z());
        var top = plan.top(stair.wall());
        var wall = mine.get(stair.wall());
        if (top.isEmpty() || !level.isLoaded(base) || wall == null || wallSpot(stair.wall(), plan, mine).isPresent()
                || rank(level.getBlockState(wall)) < plan.style().ordinal()) {
            return Optional.empty();
        }
        // The stair block of the step: the first, by the wall, is level with the wall's last block.
        int at = top.getAsInt() - step;
        var own = mine.get(cell);
        if (own != null && isWallBlock(level.getBlockState(own))) {
            boolean weaker = rank(level.getBlockState(own)) < plan.style().ordinal();
            boolean done = own.getY() + standing(own) - 1 == at;
            return weaker || !done ? Optional.of(own) : Optional.empty();
        }
        var spot = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base);
        if (!isFirmGround(spot.below()) || spot.getY() > at) {
            return Optional.empty();
        }
        boolean room = Stream.iterate(spot, above -> above.above()).limit(at - spot.getY() + 3L).allMatch(this::replaceable);
        return room ? Optional.of(spot) : Optional.empty();
    }

    /** How many blocks of ours stand one on another from {@code bottom} up. */
    private int standing(BlockPos bottom) {
        int standing = 0;
        while (isWallBlock(level.getBlockState(bottom.above(standing)))) {
            standing++;
        }
        return standing;
    }

    /**
     * How high the column standing on {@code spot} must be to reach the plan's top: the style's
     * height at least, and no more than the plan ever raises one (the ground may have changed
     * since the plan was drawn).
     */
    private static int wanted(WallPlan plan, Position column, BlockPos spot) {
        var style = plan.style();
        int most = style.height() + (style.walkable() ? WallPlan.MAX_RAISE : WallPlan.MAX_STEP);
        return Math.clamp(plan.top(column).orElse(spot.getY() + style.height()) - spot.getY(), style.height(), most);
    }

    /** Palisade 0, stone 1, brick 2 (the order of {@link Walls.Style}); the first thin walls count as a palisade. */
    private static int rank(BlockState state) {
        if (isCobblestone(state)) {
            return Walls.Style.STONE.ordinal();
        }
        return isBrick(state) ? Walls.Style.BRICK.ordinal() : Walls.Style.PALISADE.ordinal();
    }

    private boolean replaceable(BlockPos pos) {
        var state = level.getBlockState(pos);
        return state.isAir() || (state.canBeReplaced() && state.getFluidState().isEmpty());
    }

    private static BlockPos center(Village village) {
        return pos(village.site().center());
    }

    private static BlockPos pos(Position at) {
        return new BlockPos(at.x(), at.y(), at.z());
    }

    private static Position position(BlockPos pos) {
        return new Position(pos.getX(), pos.getY(), pos.getZ());
    }
}
