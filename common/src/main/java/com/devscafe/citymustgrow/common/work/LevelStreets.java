package com.devscafe.citymustgrow.common.work;

import com.devscafe.citymustgrow.common.building.LevelFootpaths;
import com.devscafe.citymustgrow.common.network.LevelRoadWorks;
import com.devscafe.citymustgrow.core.app.RoadDressings;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.planning.Streets;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Plots;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The village's main street in the world ({@link Streets}): from its square to its gates, dressed
 * by the road dresser along its branches ({@link RoadDressings#street}) in the grade of the
 * village's level and the palette of its landscape: a town's is cobbled between curbs, with a lamp
 * now and then, a city's an avenue with gutters and stone lamp posts. The cartographer lays it a
 * column at a time, each block paid from the stock, the soil made up and the air cleared with it.
 * The street keeps off the lots, the wall and the square; only what nobody built gives way to it
 * ({@link LevelRoadWorks}), and the village's own street to a better one. Every block of the way
 * and its edges is remembered ({@link StreetsSavedData}).
 */
public final class LevelStreets {

    /** The street is planned again this often (new buildings, new gates), and when the village's level changes its paving. */
    static final long PLAN_EVERY = GameTime.TICKS_PER_DAY;
    /** A village that found no street to plan looks again this soon. */
    static final long RETRY_EVERY = 1_200;
    /** What is left to pave is counted again this often. */
    static final long COUNT_EVERY = 200;

    private static final Set<Block> GROUND = Set.of(Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.COARSE_DIRT, Blocks.PODZOL,
            Blocks.MYCELIUM, Blocks.ROOTED_DIRT, Blocks.DIRT_PATH, Blocks.SAND, Blocks.RED_SAND);
    private static final Set<Block> TRAMPLED = Set.of(Blocks.AIR, Blocks.SHORT_GRASS, Blocks.FERN, Blocks.SNOW);

    /**
     * The street as last planned: its columns ({@link Streets#plan}) and its works, column by
     * column (x and z packed in one key), each column's from the bottom up.
     */
    private record Plan(long time, int level, int lots, List<Position> columns, TreeMap<Long, List<RoadDressings.Work>> works) {
    }

    private record Count(long time, int missing) {
    }

    private final ServerLevel level;
    private final LevelFootpaths footpaths;
    private final StreetsSavedData paved;
    private final LevelRoadWorks works;
    private final Map<VillageId, Plan> plans = new HashMap<>();
    private final Map<VillageId, Count> counts = new HashMap<>();

    public LevelStreets(ServerLevel level, LevelFootpaths footpaths) {
        this.level = level;
        this.footpaths = footpaths;
        this.paved = StreetsSavedData.of(level);
        this.works = new LevelRoadWorks(level);
    }

    /**
     * What the village paves its main street with: that of the highest level it reached, so a
     * village that fell keeps its cobbles; nothing before it is a town with its hall.
     */
    static Optional<Streets.Paving> pavingOf(Village village) {
        return Streets.pavingFor(VillageLevel.peak(village));
    }

    /**
     * The columns of the village's main street, planned to its {@code gates} round the {@code wall}:
     * planned again once a day, when the village has more or fewer lots, and when its level changes.
     * Empty for a village that paves nothing yet.
     */
    List<Position> streetOf(Village village, Supplier<List<Position>> gates, Supplier<? extends Collection<Position>> wall) {
        return streetOf(village, gates, wall, List::of);
    }

    /**
     * As above; the street's works also keep off the columns of {@code keptOff} (the stairs up to
     * the wall), which the street itself may still cross.
     */
    List<Position> streetOf(Village village, Supplier<List<Position>> gates, Supplier<? extends Collection<Position>> wall,
                            Supplier<? extends Collection<Position>> keptOff) {
        return planOf(village, gates, wall, keptOff).map(Plan::columns).orElse(List.of());
    }

    private Optional<Plan> planOf(Village village, Supplier<List<Position>> gates, Supplier<? extends Collection<Position>> wall,
                                  Supplier<? extends Collection<Position>> keptOff) {
        if (pavingOf(village).isEmpty()) {
            return Optional.empty();
        }
        long now = level.getGameTime();
        int lots = village.plan().lots().size();
        var last = plans.get(village.id());
        boolean stale = last == null || now < last.time() || last.level() != VillageLevel.peak(village) || last.lots() != lots
                || now - last.time() >= (last.columns().isEmpty() ? RETRY_EVERY : PLAN_EVERY);
        if (stale) {
            var built = village.plan().lots().stream().filter(lot -> !Plots.isPlot(lot)).toList();
            var closed = wall.get();
            var planned = Streets.planned(village.site().center(), LevelFootpaths.PLAZA_RADIUS, gates.get(), built, closed,
                    footpaths.ground());
            var off = new ArrayList<Position>(closed);
            off.addAll(keptOff.get());
            last = new Plan(now, VillageLevel.peak(village), lots, planned.columns(), dressed(village, planned, off));
            plans.put(village.id(), last);
            counts.remove(village.id());
        }
        return Optional.of(last);
    }

    /**
     * The street's works: its branches dressed, kept off every lot (plots too), the columns of
     * {@code closed} (the wall's, its stairs') and the square, grouped by column.
     */
    private static TreeMap<Long, List<RoadDressings.Work>> dressed(Village village, Streets.Planned planned,
                                                                   Collection<Position> closed) {
        var lots = village.plan().lots();
        var wall = closed.stream().map(column -> key(column.x(), column.z())).collect(java.util.stream.Collectors.toUnmodifiableSet());
        var center = village.site().center();
        long plaza = (long) LevelFootpaths.PLAZA_RADIUS * LevelFootpaths.PLAZA_RADIUS;
        RoadDressings.Allowed allowed = (x, z) -> {
            long dx = x - center.x();
            long dz = z - center.z();
            return dx * dx + dz * dz > plaza && !wall.contains(key(x, z)) && lots.stream()
                    .noneMatch(lot -> x >= lot.origin().x() && x <= lot.maxX() && z >= lot.origin().z() && z <= lot.maxZ());
        };
        var dressed = RoadDressings.street(planned.branches(), VillageLevel.peak(village), village.site().landscape(),
                RoadDressings.seed(village.id()), allowed);
        var byColumn = new TreeMap<Long, List<RoadDressings.Work>>();
        dressed.works().forEach(work -> byColumn.computeIfAbsent(key(work.x(), work.z()), column -> new ArrayList<>()).add(work));
        byColumn.values().forEach(column -> column.sort(Comparator.comparingInt(RoadDressings.Work::y)));
        return byColumn;
    }

    private static long key(int x, int z) {
        return (long) x << 32 | (z & 0xFFFFFFFFL);
    }

    /**
     * The building of {@code removable} that stands in the way of the village's main street to one
     * of its {@code gates} ({@link Streets#inTheWay}); none for a village that paves nothing yet.
     */
    Optional<Lot> inTheWay(Village village, List<Lot> removable, List<Position> gates, Collection<Position> wall) {
        if (pavingOf(village).isEmpty() || removable.isEmpty()) {
            return Optional.empty();
        }
        var built = village.plan().lots().stream().filter(lot -> !Plots.isPlot(lot)).toList();
        return Streets.inTheWay(village.site().center(), LevelFootpaths.PLAZA_RADIUS, gates, built, removable, wall,
                footpaths.ground());
    }

    /**
     * Treads the stretch of {@code street} over {@code freed}, the ground a building just left: a
     * beaten path at once, so the village plans no building there before the street is paved.
     * How many blocks were trodden.
     */
    int tread(List<Position> street, Lot freed) {
        int trodden = 0;
        for (var column : street) {
            boolean within = column.x() >= freed.origin().x() && column.x() <= freed.maxX()
                    && column.z() >= freed.origin().z() && column.z() <= freed.maxZ();
            var at = pos(column);
            if (!within || !level.isLoaded(at) || !isSurface(at) || !GROUND.contains(level.getBlockState(at).getBlock())
                    || level.getBlockState(at).is(Blocks.DIRT_PATH)
                    || !TRAMPLED.contains(level.getBlockState(at.above()).getBlock())) {
                continue;
            }
            if (!level.getBlockState(at.above()).isAir()) {
                level.removeBlock(at.above(), false);
            }
            level.setBlockAndUpdate(at, Blocks.DIRT_PATH.defaultBlockState());
            trodden++;
        }
        return trodden;
    }

    /**
     * Columns of the street with work left that may be done (counted now and then); the blocks of
     * its way found laid are remembered.
     */
    int missing(Village village, List<Position> street) {
        long now = level.getGameTime();
        var last = counts.get(village.id());
        if (last == null || now - last.time() >= COUNT_EVERY || now < last.time()) {
            var plan = plans.get(village.id());
            int missing = 0;
            if (plan != null && pavingOf(village).isPresent()) {
                for (var column : plan.works().values()) {
                    for (var work : column) {
                        if (work.way() && works.isLoaded(work) && works.isDone(work)) {
                            paved.add(village.id(), new Position(work.x(), work.y(), work.z()));
                        }
                    }
                    if (column.stream().anyMatch(this::isToDo)) {
                        missing++;
                    }
                }
            }
            last = new Count(now, missing);
            counts.put(village.id(), last);
        }
        return last.missing();
    }

    /**
     * The block of the street to lay next, nearest {@code near}: the lowest block left to do in
     * the nearest column whose next block the village can pay for (or that costs nothing).
     */
    Optional<Position> next(Village village, List<Position> street, BlockPos near, java.util.function.Predicate<Position> leftForLater) {
        var plan = plans.get(village.id());
        if (plan == null || pavingOf(village).isEmpty()) {
            return Optional.empty();
        }
        return plan.works().values().stream()
                .map(column -> column.stream().filter(this::isToDo).toList())
                .filter(left -> !left.isEmpty() && affordable(village, left))
                .map(left -> new Position(left.getFirst().x(), left.getFirst().y(), left.getFirst().z()))
                .filter(at -> !leftForLater.test(at))
                .min(Comparator.comparingDouble((Position at) -> pos(at).distSqr(near)).thenComparing(Comparator.naturalOrder()));
    }

    /**
     * Lays the street's column at {@code at}, bottom up: the soil, each block paid from the stock
     * (stopping at the first the village cannot pay), the air over it. True if anything was laid.
     */
    boolean pave(Village village, List<Position> street, Position at) {
        var plan = plans.get(village.id());
        if (plan == null || pavingOf(village).isEmpty()) {
            return false;
        }
        var column = plan.works().get(key(at.x(), at.z()));
        if (column == null || column.stream().noneMatch(this::isToDo)) {
            return false;
        }
        boolean laid = false;
        for (var work : column) {
            if (!isToDo(work)) {
                continue;
            }
            if (!LevelRoadWorks.isFree(work) && !RoadDressings.pay(work.item().orElseThrow(), List.of(village.stockpile()))) {
                break;
            }
            laid |= works.apply(work, this::isOwn);
            if (work.way() && works.isDone(work)) {
                paved.add(village.id(), new Position(work.x(), work.y(), work.z()));
            }
        }
        if (laid) {
            counts.remove(village.id());
        }
        return laid;
    }

    /** Whether {@code at} is a block of the street's works (as planned last). */
    boolean isStreet(Village village, Position at) {
        var plan = plans.get(village.id());
        return plan != null && plan.works().containsKey(key(at.x(), at.z()));
    }

    /** Whether the village can lay the first block left in a column: it costs nothing, or the stock pays it. */
    private static boolean affordable(Village village, List<RoadDressings.Work> left) {
        return left.stream().filter(work -> !LevelRoadWorks.isFree(work)).findFirst()
                .map(work -> RoadDressings.payable(work.item().orElseThrow(), village.stockpile()).isPresent())
                .orElse(true);
    }

    private boolean isToDo(RoadDressings.Work work) {
        return works.isToDo(work, this::isOwn);
    }

    /** A block of the village's street laid before (gravel or cobbles of old, a curb): it may give way to the street as it is now. */
    private boolean isOwn(BlockPos pos) {
        return paved.isStreet(pos) && StreetsSavedData.isPaving(level.getBlockState(pos));
    }

    /** Whether {@code at} is still what people walk on in its column (nothing was built over it since). */
    private boolean isSurface(BlockPos at) {
        return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at).getY() - 1 == at.getY();
    }

    private static BlockPos pos(Position at) {
        return new BlockPos(at.x(), at.y(), at.z());
    }
}
