package com.devscafe.citymustgrow.common.building;

import com.devscafe.citymustgrow.common.network.LevelRoadWorks;
import com.devscafe.citymustgrow.common.planning.LevelTerrain;
import com.devscafe.citymustgrow.common.work.StreetsSavedData;
import com.devscafe.citymustgrow.core.building.Facing;
import com.devscafe.citymustgrow.core.planning.Crossings;
import com.devscafe.citymustgrow.core.planning.Footpaths;
import com.devscafe.citymustgrow.core.planning.Terrain;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Plots;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Lays a building's footpath ({@link Footpaths}) as vanilla {@code dirt_path}: from its door to
 * the nearest way of the village or to the plaza, round every other lot. Only natural soil under
 * open air or short grass is turned into path, like {@code LevelRoads}; sand, stone and planks are
 * walked on as they are. Every finished building gets one, and each village's older buildings
 * once per server run (a house built before footpaths had none: a zombie trap at night).
 *
 * <p>The builder grades the path where it must (playtest 2026-12-17: a house in a pit, another
 * shut in by trunks): a wild tree on it is felled, natural ground is dug down or made up with dirt
 * to the path's height, and what nobody built is cleared from the two blocks one walks through
 * (low leaves, plants). Anything someone built is left as it is.
 */
public final class LevelFootpaths {

    /** Within this distance of the center the plaza counts as a way: the footpath may end there. */
    public static final int PLAZA_RADIUS = Footpaths.PLAZA_RADIUS;
    /** The village's ways this far from its center are joined across water ({@link Crossings}). */
    public static final int CROSSING_REACH = 64;
    private static final Set<Block> SOIL = Set.of(Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.COARSE_DIRT,
            Blocks.PODZOL, Blocks.MYCELIUM, Blocks.ROOTED_DIRT);
    private static final Set<Block> TRAMPLED = Set.of(Blocks.AIR, Blocks.SHORT_GRASS, Blocks.FERN);
    /** Ways a footpath can join: the village's lanes and roads. */
    private static final Set<Block> WAYS = Set.of(Blocks.DIRT_PATH, Blocks.GRAVEL);
    /** A door this far above the lot's ground still counts (a step, a porch). */
    private static final int DOOR_RISE = 3;
    /** The blocks above the path one walks through, cleared of what nobody built. */
    private static final int HEADROOM = 2;
    /** What the builder digs away for a path: natural ground, as the builder of houses does. */
    private static final List<TagKey<Block>> DIGGABLE = List.of(BlockTags.DIRT, BlockTags.SAND,
            BlockTags.BASE_STONE_OVERWORLD, BlockTags.SNOW, BlockTags.TERRACOTTA);

    private final ServerLevel level;
    private final StreetsSavedData streets;
    /** The avenues of the village at a center: each is laid out to the buildings that front it. */
    private final java.util.function.Function<Position, com.devscafe.citymustgrow.core.planning.Avenues> avenues;

    /** The ways of villages with no avenues. */
    public LevelFootpaths(ServerLevel level) {
        this(level, center -> com.devscafe.citymustgrow.core.planning.Avenues.NONE);
    }

    /** The ways of villages that grow along {@code avenues}: those the planner of their lots keeps clear. */
    public LevelFootpaths(ServerLevel level, java.util.function.Function<Position, com.devscafe.citymustgrow.core.planning.Avenues> avenues) {
        this.level = level;
        this.streets = StreetsSavedData.of(level);
        this.avenues = avenues;
    }

    /** The avenues these ways are laid along: {@link com.devscafe.citymustgrow.core.planning.Avenues#NONE} for every center with none. */
    public java.util.function.Function<Position, com.devscafe.citymustgrow.core.planning.Avenues> avenues() {
        return avenues;
    }

    /** The ground as people walk it, with the village's ways (paths, gravel lanes, its paved street). */
    public Footpaths.Ground ground() {
        return new Ground();
    }

    /**
     * Lays the footpath of the building on {@code lot}, whose front (where its door should be)
     * faces {@code front} if known, else the village center; and first, out to it, the avenue it
     * fronts if it fronts one, which its own path then joins. Returns the number of blocks laid.
     */
    public int connect(Village village, Lot lot, Optional<Facing> front) {
        if (!level.getGameRules().get(GameRules.MOB_GRIEFING) || Plots.isPlot(lot)) {
            return 0;
        }
        var others = village.plan().lots().stream().filter(other -> !Plots.isPlot(other)).toList();
        var before = new Ground();
        int avenue = (int) avenues.apply(village.site().center()).towards(lot, others, before::terrain).stream()
                .filter(at -> lay(at, before)).count();
        var ground = new Ground();
        var path = Footpaths.smooth(path(village, lot, front, ground));
        int laid = (int) path.stream().filter(at -> lay(at, ground)).count();
        Footpaths.railings(path, others, new Ground()).forEach(this::rail);
        return avenue + laid;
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
        var ground = new Ground();
        var others = village.plan().lots().stream().filter(other -> !Plots.isPlot(other)).toList();
        var footpaths = village.plan().lots().stream()
                .filter(lot -> !Plots.isPlot(lot))
                .filter(lot -> !village.isUnderway(lot))
                .flatMap(lot -> Footpaths.bridges(path(village, lot, Optional.empty(), ground), ground).stream());
        var crossings = Crossings.plan(village.site().center(), CROSSING_REACH, others, ground).stream()
                .flatMap(crossing -> Footpaths.bridges(crossing, ground).stream());
        return Stream.concat(footpaths, crossings).distinct().toList();
    }

    /** The building's footpath, leaving its door at its floor: under the door block, or the lot's level without one. */
    private List<Position> path(Village village, Lot lot, Optional<Facing> front, Ground ground) {
        var center = village.site().center();
        var facing = front.orElseGet(() -> towards(lot, center));
        var doorway = doorOf(lot, center);
        var door = Footpaths.outside(lot, doorway, facing.dx(), facing.dz());
        int floor = doorway.map(block -> block.y() - 1).orElse(lot.origin().y());
        var others = village.plan().lots().stream().filter(other -> !Plots.isPlot(other)).toList();
        return Footpaths.plan(door, floor, center, PLAZA_RADIUS, others, ground);
    }

    /** Whether a bridge's deck goes at {@code at}: still open water at the surface. */
    public boolean isOpenWater(BlockPos at) {
        return level.isLoaded(at) && level.getBlockState(at).is(Blocks.WATER)
                && level.getBlockState(at.above()).isAir();
    }

    /** Lays the footpaths of all the village's finished buildings (each joins the nearest way, so most are short). */
    public int connectAll(Village village) {
        return village.plan().lots().stream()
                .filter(lot -> !village.isUnderway(lot))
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
     * Grades the path's column to the path's height and lays it as {@code dirt_path}: a wild tree on
     * it is felled, natural ground above the path is dug away and a hollow under it made up with
     * dirt, the headroom is cleared of what nobody built. Water (a bridge's column) and anything
     * someone built are left as they are: false then, and when there is no soil to tread into path.
     */
    private boolean lay(Position at, Ground ground) {
        var column = ground.terrain(at.x(), at.z());
        if (column.surface() == Terrain.Surface.TREE) {
            fell(new BlockPos(at.x(), column.groundY() + 1, at.z()));
        }
        var top = surface(at.x(), at.z());
        if (top.isEmpty() || !level.getFluidState(top.get()).isEmpty()) {
            return false;
        }
        for (int y = top.get().getY(); y > at.y(); y--) {
            if (!dig(new BlockPos(at.x(), y, at.z()))) {
                return false;
            }
        }
        // Soil is made up only over natural ground, never on someone's floor.
        if (at.y() > top.get().getY() && !isNatural(level.getBlockState(top.get()))) {
            return false;
        }
        for (int y = top.get().getY() + 1; y <= at.y(); y++) {
            if (!makeUp(new BlockPos(at.x(), y, at.z()))) {
                return false;
            }
        }
        var floor = new BlockPos(at.x(), at.y(), at.z());
        for (int up = 1; up <= HEADROOM; up++) {
            clearHead(floor.above(up));
        }
        if (!SOIL.contains(level.getBlockState(floor).getBlock()) || !TRAMPLED.contains(level.getBlockState(floor.above()).getBlock())) {
            return false;
        }
        return level.setBlockAndUpdate(floor, Blocks.DIRT_PATH.defaultBlockState());
    }

    /** Fells the trunk standing from {@code foot} up: its logs go; its leaves, with no log left, wither. */
    private void fell(BlockPos foot) {
        var wood = level.getBlockState(foot);
        if (!wood.is(BlockTags.LOGS)) {
            return;
        }
        for (var log = foot; level.getBlockState(log).is(wood.getBlock()); log = log.above()) {
            level.setBlock(log, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    /** Digs a block of natural ground (or a plant) away; false for anything someone built. */
    private boolean dig(BlockPos pos) {
        var state = level.getBlockState(pos);
        if (state.isAir()) {
            return true;
        }
        if (!state.getFluidState().isEmpty() || !(state.canBeReplaced() || isNatural(state))) {
            return false;
        }
        return level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
    }

    private static boolean isNatural(BlockState state) {
        return DIGGABLE.stream().anyMatch(state::is);
    }

    /** Makes the ground up with a block of dirt where there is air or a plant; false where something stands. */
    private boolean makeUp(BlockPos pos) {
        var state = level.getBlockState(pos);
        if (!(state.isAir() || (state.canBeReplaced() && state.getFluidState().isEmpty()))) {
            return false;
        }
        return level.setBlockAndUpdate(pos, Blocks.DIRT.defaultBlockState());
    }

    /** Clears a block one walks through of what nobody built: plants, snow, leaves that grew there. */
    private void clearHead(BlockPos pos) {
        var state = level.getBlockState(pos);
        boolean wildLeaves = state.is(BlockTags.LEAVES) && state.hasProperty(LeavesBlock.PERSISTENT)
                && !state.getValue(LeavesBlock.PERSISTENT);
        boolean plant = !state.isAir() && state.canBeReplaced() && state.getFluidState().isEmpty();
        if (wildLeaves || plant) {
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        }
    }

    /** The block people walk on in the column, if it is loaded. */
    private Optional<BlockPos> surface(int x, int z) {
        var column = new BlockPos(x, level.getMinY(), z);
        if (!level.isLoaded(column)) {
            return Optional.empty();
        }
        return Optional.of(level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column).below());
    }

    /**
     * The ground as people walk it: firm tops (and dirt paths), not water or lava, not fences or
     * walls, not the trunk of a wild tree (it is {@link #felled}). Natural ground may be graded.
     */
    private final class Ground implements Footpaths.Ground {

        private final LevelTerrain terrain = new LevelTerrain(level);
        /** Each column as the lot planner sees it, read once: telling a wild tree or natural ground costs. */
        private final Map<Long, Terrain.Column> columns = new HashMap<>();

        Terrain.Column terrain(int x, int z) {
            return columns.computeIfAbsent(((long) x << 32) ^ (z & 0xFFFFFFFFL), key -> terrain.column(x, z));
        }

        @Override
        public OptionalInt felled(int x, int z) {
            var column = terrain(x, z);
            return column.surface() == Terrain.Surface.TREE ? OptionalInt.of(column.groundY()) : OptionalInt.empty();
        }

        @Override
        public boolean diggable(int x, int z) {
            var surface = terrain(x, z).surface();
            return surface == Terrain.Surface.BUILDABLE || surface == Terrain.Surface.TREE;
        }

        @Override
        public OptionalInt height(int x, int z) {
            if (terrain(x, z).surface() == Terrain.Surface.TREE) {
                return OptionalInt.empty();
            }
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
