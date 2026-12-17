package com.devscafe.citymustgrow.common.building;

import com.devscafe.citymustgrow.common.network.LevelRoadWorks;
import com.devscafe.citymustgrow.common.work.StreetsSavedData;
import com.devscafe.citymustgrow.core.building.Facing;
import com.devscafe.citymustgrow.core.planning.Crossings;
import com.devscafe.citymustgrow.core.planning.Footpaths;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Plots;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Lays a building's footpath ({@link Footpaths}) as vanilla {@code dirt_path}: from its door to
 * the nearest way of the village or to the plaza, round every other lot. Only natural soil under
 * open air or short grass is turned into path, like {@code LevelRoads}; sand, stone and planks are
 * walked on as they are. Every finished building gets one, and each village's older buildings
 * once per server run (a house built before footpaths had none: a zombie trap at night).
 */
public final class LevelFootpaths {

    /** Within this distance of the center the plaza counts as a way: the footpath may end there. */
    public static final int PLAZA_RADIUS = 4;
    /** The village's ways this far from its center are joined across water ({@link Crossings}). */
    public static final int CROSSING_REACH = 64;
    private static final Set<Block> SOIL = Set.of(Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.COARSE_DIRT,
            Blocks.PODZOL, Blocks.MYCELIUM, Blocks.ROOTED_DIRT);
    private static final Set<Block> TRAMPLED = Set.of(Blocks.AIR, Blocks.SHORT_GRASS, Blocks.FERN);
    /** Ways a footpath can join: the village's lanes and roads. */
    private static final Set<Block> WAYS = Set.of(Blocks.DIRT_PATH, Blocks.GRAVEL);
    /** A door this far above the lot's ground still counts (a step, a porch). */
    private static final int DOOR_RISE = 3;

    private final ServerLevel level;
    private final StreetsSavedData streets;

    public LevelFootpaths(ServerLevel level) {
        this.level = level;
        this.streets = StreetsSavedData.of(level);
    }

    /** The ground as people walk it, with the village's ways (paths, gravel lanes, its paved street). */
    public Footpaths.Ground ground() {
        return new Ground();
    }

    /**
     * Lays the footpath of the building on {@code lot}, whose front (where its door should be)
     * faces {@code front} if known, else the village center. Returns the number of blocks laid.
     */
    public int connect(Village village, Lot lot, Optional<Facing> front) {
        if (!level.getGameRules().get(GameRules.MOB_GRIEFING) || Plots.isPlot(lot)) {
            return 0;
        }
        var path = Footpaths.smooth(path(village, lot, front));
        int laid = (int) path.stream().filter(this::pave).count();
        var others = village.plan().lots().stream().filter(other -> !Plots.isPlot(other)).toList();
        Footpaths.railings(path, others, new Ground()).forEach(this::rail);
        return laid;
    }

    /** A fence beside the path where the ground drops away, so nobody walks off the edge at night. */
    private void rail(Position at) {
        var pos = new BlockPos(at.x(), at.y(), at.z());
        var state = level.getBlockState(pos);
        if (!level.isLoaded(pos) || !(state.isAir() || (state.canBeReplaced() && state.getFluidState().isEmpty()))) {
            return;
        }
        level.setBlockAndUpdate(pos, Blocks.OAK_FENCE.defaultBlockState());
        level.setBlockAndUpdate(pos, Block.updateFromNeighbourShapes(level.getBlockState(pos), level, pos));
    }

    /**
     * The bridges the village's ways need: the columns over water (at the water's surface) of the
     * paths of its finished buildings that cannot walk round it, and of the crossings that join
     * its ways where water parts them ({@link Crossings}: paths that stop at a river on both
     * banks). The cartographer lays them.
     */
    public List<Position> bridges(Village village) {
        var underway = village.underway();
        var ground = new Ground();
        var others = village.plan().lots().stream().filter(other -> !Plots.isPlot(other)).toList();
        var footpaths = village.plan().lots().stream()
                .filter(lot -> !Plots.isPlot(lot))
                .filter(lot -> underway.filter(lot::equals).isEmpty())
                .flatMap(lot -> Footpaths.bridges(path(village, lot, Optional.empty()), ground).stream());
        var crossings = Crossings.plan(village.site().center(), CROSSING_REACH, others, ground).stream()
                .flatMap(crossing -> Footpaths.bridges(crossing, ground).stream());
        return Stream.concat(footpaths, crossings).distinct().toList();
    }

    private List<Position> path(Village village, Lot lot, Optional<Facing> front) {
        var center = village.site().center();
        var facing = front.orElseGet(() -> towards(lot, center));
        var door = Footpaths.outside(lot, doorOf(lot, center), facing.dx(), facing.dz());
        var others = village.plan().lots().stream().filter(other -> !Plots.isPlot(other)).toList();
        return Footpaths.plan(door, center, PLAZA_RADIUS, others, new Ground());
    }

    /** Whether a bridge's deck goes at {@code at}: still open water at the surface. */
    public boolean isOpenWater(BlockPos at) {
        return level.isLoaded(at) && level.getBlockState(at).is(Blocks.WATER)
                && level.getBlockState(at.above()).isAir();
    }

    /** Lays the footpaths of all the village's finished buildings (each joins the nearest way, so most are short). */
    public int connectAll(Village village) {
        var underway = village.underway();
        return village.plan().lots().stream()
                .filter(lot -> underway.filter(lot::equals).isEmpty())
                .mapToInt(lot -> connect(village, lot, Optional.empty()))
                .sum();
    }

    /** The side of the lot that faces the center. */
    static Facing towards(Lot lot, Position center) {
        double dx = center.x() - (lot.origin().x() + (lot.width() - 1) / 2.0);
        double dz = center.z() - (lot.origin().z() + (lot.depth() - 1) / 2.0);
        if (Math.abs(dx) >= Math.abs(dz)) {
            return dx >= 0 ? Facing.EAST : Facing.WEST;
        }
        return dz >= 0 ? Facing.SOUTH : Facing.NORTH;
    }

    /** A door on the lot's edge, the one closest to the center if there are several. */
    private Optional<Position> doorOf(Lot lot, Position center) {
        int y0 = lot.origin().y();
        return edge(lot)
                .flatMap(column -> IntStream.rangeClosed(y0, y0 + DOOR_RISE)
                        .mapToObj(y -> new BlockPos(column.x(), y, column.z())))
                .filter(level::isLoaded)
                .filter(pos -> {
                    var state = level.getBlockState(pos);
                    return state.is(BlockTags.DOORS) && state.hasProperty(DoorBlock.HALF)
                            && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER;
                })
                .map(pos -> new Position(pos.getX(), pos.getY(), pos.getZ()))
                .min(Comparator.comparingLong((Position at) -> at.horizontalDistanceSquared(center)));
    }

    private static Stream<Position> edge(Lot lot) {
        int y = lot.origin().y();
        var xs = IntStream.rangeClosed(lot.origin().x(), lot.maxX()).boxed()
                .flatMap(x -> Stream.of(new Position(x, y, lot.origin().z()), new Position(x, y, lot.maxZ())));
        var zs = IntStream.rangeClosed(lot.origin().z() + 1, lot.maxZ() - 1).boxed()
                .flatMap(z -> Stream.of(new Position(lot.origin().x(), y, z), new Position(lot.maxX(), y, z)));
        return Stream.concat(xs, zs);
    }

    /**
     * Lays the path's column as {@code dirt_path}; a filled dip ({@link Footpaths#smooth}) is first
     * raised with dirt to the path's height.
     */
    private boolean pave(Position at) {
        var top = surface(at.x(), at.z());
        if (top.isEmpty()) {
            return false;
        }
        var ground = top.get();
        if (at.y() > ground.getY() && at.y() - ground.getY() <= 2 && SOIL.contains(level.getBlockState(ground).getBlock())) {
            for (int y = ground.getY() + 1; y <= at.y(); y++) {
                var fill = new BlockPos(at.x(), y, at.z());
                var state = level.getBlockState(fill);
                if (!(state.isAir() || (state.canBeReplaced() && state.getFluidState().isEmpty()))) {
                    return false;
                }
                level.setBlockAndUpdate(fill, Blocks.DIRT.defaultBlockState());
            }
            ground = new BlockPos(at.x(), at.y(), at.z());
        }
        var cover = level.getBlockState(ground.above());
        if (!SOIL.contains(level.getBlockState(ground).getBlock()) || !TRAMPLED.contains(cover.getBlock())) {
            return false;
        }
        if (!cover.isAir()) {
            level.removeBlock(ground.above(), false);
        }
        return level.setBlockAndUpdate(ground, Blocks.DIRT_PATH.defaultBlockState());
    }

    /** The block people walk on in the column, if it is loaded. */
    private Optional<BlockPos> surface(int x, int z) {
        var column = new BlockPos(x, level.getMinY(), z);
        if (!level.isLoaded(column)) {
            return Optional.empty();
        }
        return Optional.of(level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column).below());
    }

    /** The ground as people walk it: firm tops (and dirt paths), not water or lava, not fences or walls. */
    private final class Ground implements Footpaths.Ground {

        @Override
        public OptionalInt height(int x, int z) {
            var street = surface(x, z).filter(top -> streets.isStreet(top) && LevelRoadWorks.isHalfStep(level.getBlockState(top)));
            if (street.isPresent()) {
                // The street's half step is walked as the block under it: a street planned again keeps its height.
                return OptionalInt.of(street.get().getY() - 1);
            }
            // A dirt path is a little lower than a block, so not a firm top, but it is walked like one.
            return surface(x, z)
                    .filter(top -> level.getFluidState(top).isEmpty())
                    .filter(top -> level.getBlockState(top).isFaceSturdy(level, top, Direction.UP)
                            || level.getBlockState(top).is(Blocks.DIRT_PATH))
                    .filter(top -> !level.getBlockState(top).is(BlockTags.FENCES) && !level.getBlockState(top).is(BlockTags.WALLS))
                    .map(top -> OptionalInt.of(top.getY()))
                    .orElse(OptionalInt.empty());
        }

        @Override
        public OptionalInt water(int x, int z) {
            return surface(x, z)
                    .filter(LevelFootpaths.this::isOpenWater)
                    .map(top -> OptionalInt.of(top.getY()))
                    .orElse(OptionalInt.empty());
        }

        @Override
        public boolean isPath(int x, int z) {
            return surface(x, z)
                    .map(top -> WAYS.contains(level.getBlockState(top).getBlock())
                            || streets.isStreet(top) && StreetsSavedData.isPaving(level.getBlockState(top)))
                    .orElse(false);
        }
    }
}
