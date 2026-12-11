package com.devscafe.citymustgrow.common.work;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.building.LevelFootpaths;
import com.devscafe.citymustgrow.common.defense.VillageOutline;
import com.devscafe.citymustgrow.common.defense.WallWalk;
import com.devscafe.citymustgrow.core.defense.WallPlan;
import com.devscafe.citymustgrow.core.defense.WallPosts;
import com.devscafe.citymustgrow.core.defense.Walls;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.planning.Bridges;
import com.devscafe.citymustgrow.core.planning.Streets;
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
 * ({@link #giveUp}).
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
            var crossed = whole.stream().filter(this::isCrossed).toList();
            var wall = crossed.size() >= MIN_WAY_GATES ? whole : Walls.outline(points, village.site().center());
            walls.put(village.id(), wall);
            rings.put(village.id(), whole);
            plans.remove(village.id());
            stairs.remove(village.id());
            // Its gates: the gaps of the ring (the gateways cut on the axes) and where its ways cross it.
            var standing = Set.copyOf(wall);
            var open = Set.copyOf(crossed);
            closed.put(village.id(), wall.stream().filter(column -> !open.contains(column)).toList());
            gates.put(village.id(), Streets.gates(Stream.concat(crossed.stream(),
                    whole.stream().filter(column -> !standing.contains(column))).toList()));
            // What stays: the ring's columns and the stairs up to it.
            var kept = new HashSet<>(wall);
            planOf(village).ifPresent(plan -> stairs.getOrDefault(village.id(), List.of())
                    .forEach(stair -> kept.addAll(stair.cells())));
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
        var ring = new HashMap<Position, WallPlan.Column>();
        whole.forEach(column -> ring.put(column, look(column, mine, !standing.contains(column))));
        var plan = WallPlan.of(ring, style.get());
        plans.put(village.id(), plan);
        stairs.put(village.id(), plan.stairs(Walls.interior(whole), (x, z) -> floorAt(new Position(x, 0, z), mine)));
        if (plan.waterColumns() > 0) {
            CityMustGrow.LOG.debug("{}: {} of the ring's {} columns are water, left open; {} to wall in {} stretches",
                    village.name(), plan.waterColumns(), whole.size(), plan.columns().size(), plan.stretches().size());
        }
        return Optional.of(plan);
    }

    /** The style of the village's wall: that of its level, unless a debug command set another. */
    private Optional<Walls.Style> styleOf(Village village) {
        var set = forced.get(village.id());
        return set != null ? Optional.of(set) : Walls.styleFor(VillageLevel.of(village));
    }

    /** What {@link #raiseNow} did. */
    public record Raised(Optional<Walls.Style> style, int columns, int steps, int left, int water) {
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
        var style = asLevel.isPresent() ? Walls.styleFor(asLevel.getAsInt()) : Walls.styleFor(VillageLevel.of(village));
        if (style.isEmpty()) {
            return new Raised(Optional.empty(), 0, 0, 0, 0);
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
            // The columns, then the stairs up to them; again while something more was laid (a
            // column takes the place of what stood in its way).
            for (int pass = 0; pass < 3; pass++) {
                var mine = ours(village);
                int before = columns + steps;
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
                if (columns + steps == before) {
                    break;
                }
            }
            var mine = ours(village);
            int left = (int) plan.columns().stream().filter(column -> wallSpot(column, plan, mine).isPresent()).count();
            notBefore.remove(village.id());
            return new Raised(style, columns, steps, left, plan.waterColumns());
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
        forced.remove(village.id());
        outlinedAt.remove(village.id());
        plans.remove(village.id());
        stairs.remove(village.id());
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
            return "no wall at level " + VillageLevel.of(village);
        }
        var setByDebug = forced.containsKey(village.id()) ? " (set by debug, whatever its level)" : "";
        var mine = ours(village);
        long toBuild = plan.get().columns().stream().filter(column -> wallSpot(column, plan.get(), mine).isPresent()).count();
        var steps = stairsOf(village);
        return ("%s wall, ring of %d columns: %d to wall in %d stretches (%d still to build), %d water left open, %d stairs,"
                + " %d posts for archers on the walk%s")
                .formatted(plan.get().style().name().toLowerCase(java.util.Locale.ROOT) + setByDebug,
                        rings.getOrDefault(village.id(), List.of()).size(), plan.get().columns().size(),
                        plan.get().stretches().size(), toBuild, plan.get().waterColumns(), steps.size(),
                        surveyWalk(village).posts().size(),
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

    /** The bottom block of each column the village built (wall or stairs), by its column (y 0). */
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
            var item = state.is(Blocks.OAK_FENCE) ? "oak_log" : state.is(Blocks.COBBLESTONE_WALL) || state.is(Blocks.COBBLESTONE)
                    || state.is(Blocks.COBBLESTONE_STAIRS) ? "cobblestone" : "stone_bricks";
            if (!free) {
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
        return isThinWall(state) || state.is(Blocks.COBBLESTONE) || state.is(Blocks.STONE_BRICKS)
                || state.is(Blocks.COBBLESTONE_STAIRS) || state.is(Blocks.STONE_BRICK_STAIRS);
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
        return plan.get().columns().stream().noneMatch(column -> wallSpot(column, plan.get(), mine).isPresent());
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
            var block = streets.next(village, streetOf(village), near);
            if (block.isPresent()) {
                return block;
            }
        }
        var plan = planOf(village).filter(drawn -> Walls.cost(drawn.style(), village.stockpile()).isPresent());
        if (plan.isEmpty() || !ordered.test(village, VillageWork.WALL)) {
            return Optional.empty();
        }
        var mine = ours(village);
        // The wall first, each stretch's stairs once the column they lead up to stands.
        return Stream.concat(
                        plan.get().columns().stream().flatMap(column -> wallSpot(column, plan.get(), mine).stream()),
                        stairsOf(village).stream().flatMap(stair -> java.util.stream.IntStream.rangeClosed(1, stair.steps()).boxed()
                                .flatMap(step -> stairSpot(stair, step, plan.get(), mine).stream())))
                .filter(at -> !waiting(village, at))
                .min(nearest)
                .map(LevelCartography::position);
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
        var style = plan.get().style();
        var mine = ours(village);
        var column = new Position(at.x(), 0, at.z());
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
        var block = switch (style) {
            case PALISADE -> Blocks.OAK_FENCE;
            case STONE -> Blocks.COBBLESTONE;
            case BRICK -> Blocks.STONE_BRICKS;
        };
        for (int up = 0; up < height; up++) {
            var place = pos.above(up);
            if (!level.getBlockState(place).isAir()) {
                level.removeBlock(place, false);
            }
            var state = block.defaultBlockState();
            if (facing.isPresent() && up == height - 1) {
                state = (style == Walls.Style.STONE ? Blocks.COBBLESTONE_STAIRS : Blocks.STONE_BRICK_STAIRS).defaultBlockState()
                        .setValue(net.minecraft.world.level.block.StairBlock.FACING, facing.get());
            }
            level.setBlockAndUpdate(place, state);
        }
        for (int up = 0; up < height; up++) {
            var place = pos.above(up);
            level.setBlockAndUpdate(place, Block.updateFromNeighbourShapes(level.getBlockState(place), level, place));
        }
        built.add(village.id(), at);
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
        if (state.is(Blocks.COBBLESTONE) || state.is(Blocks.COBBLESTONE_STAIRS)) {
            return Walls.Style.STONE.ordinal();
        }
        return state.is(Blocks.STONE_BRICKS) || state.is(Blocks.STONE_BRICK_STAIRS) ? Walls.Style.BRICK.ordinal()
                : Walls.Style.PALISADE.ordinal();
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
