package com.devscafe.citymustgrow.common.work;

import com.devscafe.citymustgrow.common.building.LevelFootpaths;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.planning.Streets;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Plots;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The village's main street in the world ({@link Streets}): from its square to its gates, paved by
 * its cartographer block by block, each paid from the stock. A town lays gravel over the beaten
 * earth, a city cobbles. Only soil, sand and the village's own paths under open sky are paved;
 * a bridge's deck, rock and anything built are walked on as they are. Every block paved is
 * remembered ({@link StreetsSavedData}).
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

    private record Plan(long time, Optional<Streets.Paving> paving, int lots, List<Position> columns) {
    }

    private record Count(long time, int missing) {
    }

    private final ServerLevel level;
    private final LevelFootpaths footpaths;
    private final StreetsSavedData paved;
    private final Map<VillageId, Plan> plans = new HashMap<>();
    private final Map<VillageId, Count> counts = new HashMap<>();

    public LevelStreets(ServerLevel level, LevelFootpaths footpaths) {
        this.level = level;
        this.footpaths = footpaths;
        this.paved = StreetsSavedData.of(level);
    }

    /** What the village paves its main street with now; nothing before it is a town with its hall. */
    static Optional<Streets.Paving> pavingOf(Village village) {
        return Streets.pavingFor(VillageLevel.of(village));
    }

    /**
     * The columns of the village's main street, planned to its {@code gates} round the {@code wall}:
     * planned again once a day, when the village has more or fewer lots, and when its level changes
     * the paving. Empty for a village that paves nothing yet.
     */
    List<Position> streetOf(Village village, Supplier<List<Position>> gates, Supplier<? extends Collection<Position>> wall) {
        var paving = pavingOf(village);
        if (paving.isEmpty()) {
            return List.of();
        }
        long now = level.getGameTime();
        int lots = village.plan().lots().size();
        var last = plans.get(village.id());
        boolean stale = last == null || now < last.time() || !last.paving().equals(paving) || last.lots() != lots
                || now - last.time() >= (last.columns().isEmpty() ? RETRY_EVERY : PLAN_EVERY);
        if (stale) {
            var built = village.plan().lots().stream().filter(lot -> !Plots.isPlot(lot)).toList();
            last = new Plan(now, paving, lots, Streets.plan(village.site().center(), LevelFootpaths.PLAZA_RADIUS, gates.get(),
                    built, wall.get(), footpaths.ground()));
            plans.put(village.id(), last);
            counts.remove(village.id());
        }
        return last.columns();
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

    /** Blocks of the street still to pave (counted now and then); the ones found paved are remembered. */
    int missing(Village village, List<Position> street) {
        long now = level.getGameTime();
        var last = counts.get(village.id());
        if (last == null || now - last.time() >= COUNT_EVERY || now < last.time()) {
            var paving = pavingOf(village);
            int missing = 0;
            if (paving.isPresent()) {
                for (var column : street) {
                    var at = pos(column);
                    if (!level.isLoaded(at)) {
                        continue;
                    }
                    if (isDone(at, paving.get())) {
                        paved.add(village.id(), column);
                    } else if (isPavable(at, paving.get())) {
                        missing++;
                    }
                }
            }
            last = new Count(now, missing);
            counts.put(village.id(), last);
        }
        return last.missing();
    }

    /** The block of the street to pave next, nearest {@code near}, if the village can pay for one. */
    Optional<Position> next(Village village, List<Position> street, BlockPos near) {
        var paving = pavingOf(village);
        if (paving.isEmpty() || Streets.cost(paving.get(), village.stockpile()).isEmpty()) {
            return Optional.empty();
        }
        return street.stream()
                .filter(column -> isPavable(pos(column), paving.get()))
                .min(Comparator.comparingDouble((Position column) -> pos(column).distSqr(near)).thenComparing(Comparator.naturalOrder()));
    }

    /** Paves the street's block at {@code at} if it is still to pave and the village can pay. True if paved. */
    boolean pave(Village village, List<Position> street, Position at) {
        var paving = pavingOf(village);
        var pos = pos(at);
        if (paving.isEmpty() || !street.contains(at) || !isPavable(pos, paving.get()) || !Streets.pay(paving.get(), village.stockpile())) {
            return false;
        }
        if (!level.getBlockState(pos.above()).isAir()) {
            level.removeBlock(pos.above(), false);
        }
        level.setBlockAndUpdate(pos, block(pos, paving.get()).defaultBlockState());
        paved.add(village.id(), at);
        counts.remove(village.id());
        return true;
    }

    /** Whether {@code at} is a block of the planned street. */
    boolean isStreet(List<Position> street, Position at) {
        return street.contains(at);
    }

    /** Gravel; cobbles with a stone of andesite here and there, the same for a place every time. */
    private static Block block(BlockPos pos, Streets.Paving paving) {
        if (paving == Streets.Paving.GRAVEL) {
            return Blocks.GRAVEL;
        }
        return Math.floorMod(pos.getX() * 31 + pos.getZ() * 17 + (pos.getX() ^ pos.getZ()) * 7, 5) == 0 ? Blocks.ANDESITE : Blocks.COBBLESTONE;
    }

    /** Paved as the village's level calls for: a city's cobbles do for a town's gravel, not the other way round. */
    private boolean isDone(BlockPos at, Streets.Paving paving) {
        var state = level.getBlockState(at);
        boolean cobbles = state.is(Blocks.COBBLESTONE) || state.is(Blocks.ANDESITE);
        return isSurface(at) && (cobbles || paving == Streets.Paving.GRAVEL && state.is(Blocks.GRAVEL));
    }

    /**
     * Whether the block is the village's to pave: still the walking surface of its column, soil,
     * sand or a path (or gravel, for cobbles) with firm ground under it and nothing but air, grass
     * or a little snow on top.
     */
    private boolean isPavable(BlockPos at, Streets.Paving paving) {
        if (!level.isLoaded(at) || !isSurface(at) || isDone(at, paving)) {
            return false;
        }
        BlockState state = level.getBlockState(at);
        boolean ground = GROUND.contains(state.getBlock()) || paving == Streets.Paving.COBBLED && state.is(Blocks.GRAVEL);
        return ground && TRAMPLED.contains(level.getBlockState(at.above()).getBlock())
                && level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP);
    }

    /** Whether {@code at} is still what people walk on in its column (nothing was built over it since). */
    private boolean isSurface(BlockPos at) {
        return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at).getY() - 1 == at.getY();
    }

    private static BlockPos pos(Position at) {
        return new BlockPos(at.x(), at.y(), at.z());
    }
}
