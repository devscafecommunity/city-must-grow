package com.devscafe.citymustgrow.common.network;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.app.RoadBridges;
import com.devscafe.citymustgrow.core.app.RoadDressings;
import com.devscafe.citymustgrow.core.network.RoadGround;
import com.devscafe.citymustgrow.core.network.RoadPoint;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Roads in the world. A road between villages is dressed ({@link RoadDressings}): its works are
 * laid here ({@link #lay}) over the ground as {@link #survey} reads it, with the builder's rules
 * ({@link LevelRoadWorks}). Where it meets a river it bridges it ({@code RoadBridges}), its piers
 * carried down to the bed ({@link #bed}); over water no bridge spans, it is still a plank deck
 * ({@link #pave(RoadPoint, BooleanSupplier)} on a water column).
 *
 * <p>The plain path of before stays as {@link #pave(RoadPoint)}: vanilla {@code dirt_path}, three blocks wide, the way a shovel would:
 * only on natural soil (grass, dirt...) whose top is open to the sky or covered by short grass or
 * ferns, which are trampled. Anything else on the way (a house, a field, stone, water) is left as
 * it is and the road simply has a gap there. Over water (a river the planner chose to bridge) it
 * lays an oak plank deck at the surface, paid for by the villages ({@code payPlank}: one log lays a
 * column and its four neighbours, so a three-wide deck costs about a log every other column). Acts only in entity-ticking chunks (a player is near) and only while
 * {@code mob_griefing} is on.
 */
public final class LevelRoads {

    private static final Set<Block> SOIL = Set.of(Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.COARSE_DIRT,
            Blocks.PODZOL, Blocks.MYCELIUM, Blocks.ROOTED_DIRT);
    private static final Set<Block> TRAMPLED = Set.of(Blocks.AIR, Blocks.SHORT_GRASS, Blocks.FERN);
    /** The column and its four neighbours: a three-wide road whichever way it runs. */
    private static final List<int[]> WIDTH = List.of(new int[] {0, 0}, new int[] {1, 0}, new int[] {-1, 0},
            new int[] {0, 1}, new int[] {0, -1});

    private final ServerLevel level;
    private final LevelRoadWorks works;

    public LevelRoads(ServerLevel level) {
        this.level = level;
        this.works = new LevelRoadWorks(level);
    }

    /** A stack of more paving blocks than this, natural rock aside, is something built (a wall), not a way. */
    static final int PAVED_DEPTH = 2;

    /** The ground as {@link #survey(java.util.function.LongPredicate)} reads it, no block known to be a road's. */
    public RoadGround survey() {
        return survey(pos -> false);
    }

    /**
     * The ground a road is dressed over: the top of each column under the trunks, leaves, plants
     * and snow on it. Natural ground, and a road laid before, is land (a road's half step counted
     * as the block under it, so a road dressed again keeps its height); water is water; anything
     * built is unknown, and the road leaves a gap there as it always did. Unloaded columns are
     * unknown too: never loaded to dress a road.
     *
     * <p>A paving block is a way only if a road laid it ({@code roads}, by
     * {@link BlockPos#asLong}) or it lies shallow, on no more than {@link #PAVED_DEPTH} paving
     * blocks: a stone wall's walk is paving blocks too, and no ground to lay a road on.
     */
    public RoadGround survey(java.util.function.LongPredicate roads) {
        return (x, z) -> {
            var column = new BlockPos(x, 0, z);
            if (!level.isLoaded(column)) {
                return new RoadGround.Cell(level.getMinY(), RoadGround.Ground.UNKNOWN);
            }
            var top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column).below();
            while (top.getY() > level.getMinY() && isOver(level.getBlockState(top))) {
                top = top.below();
            }
            var state = level.getBlockState(top);
            if (!state.getFluidState().isEmpty()) {
                return new RoadGround.Cell(top.getY(), state.getFluidState().is(FluidTags.WATER)
                        ? RoadGround.Ground.WATER : RoadGround.Ground.LAVA);
            }
            if (LevelRoadWorks.isRoadBlock(state) && !roads.test(top.asLong()) && isBuilt(top)) {
                return new RoadGround.Cell(top.getY(), RoadGround.Ground.UNKNOWN);
            }
            if (LevelRoadWorks.isRoadBlock(state)) {
                return new RoadGround.Cell(LevelRoadWorks.isHalfStep(state) ? top.getY() - 1 : top.getY(), RoadGround.Ground.OPEN);
            }
            return works.isClearable(top, state) ? new RoadGround.Cell(top.getY(), RoadGround.Ground.OPEN)
                    : new RoadGround.Cell(top.getY(), RoadGround.Ground.UNKNOWN);
        };
    }

    /**
     * The river bed under a column: the top of the first block under the water that stops a body
     * (sand, gravel, rock; not the weed). For a column not loaded, the bed is taken to be where the
     * bridge's plan has it, and nothing is carried down.
     */
    public RoadBridges.Bed bed() {
        return (x, z) -> {
            var column = new BlockPos(x, 0, z);
            if (!level.isLoaded(column)) {
                return Integer.MAX_VALUE;
            }
            return level.getHeightmapPos(Heightmap.Types.OCEAN_FLOOR, column).below().getY();
        };
    }

    /** Whether a paving block tops a stack of more than {@link #PAVED_DEPTH} of them, natural rock aside. */
    private boolean isBuilt(BlockPos top) {
        int depth = 0;
        for (var at = top; at.getY() > level.getMinY() && depth <= PAVED_DEPTH; at = at.below()) {
            var state = level.getBlockState(at);
            if (!LevelRoadWorks.isRoadBlock(state) || state.is(Blocks.GRAVEL) || state.is(Blocks.ANDESITE)
                    || state.is(Blocks.DIRT_PATH)) {
                break;
            }
            depth++;
        }
        return depth > PAVED_DEPTH;
    }

    /** What stands on the ground rather than being it: a trunk, leaves, a plant, snow, air. */
    private static boolean isOver(net.minecraft.world.level.block.state.BlockState state) {
        return state.isAir() || state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES)
                || state.canBeReplaced() && state.getFluidState().isEmpty();
    }

    /**
     * Lays a road's works where a player is near (entity-ticking chunks) and while
     * {@code mob_griefing} is on, bottom up: each block laid is paid first ({@code pay}, asked with
     * its item; a block nobody can pay is left for later, and so is what stands on it), the air and the soil cost nothing.
     * Returns the blocks changed.
     */
    public int lay(List<RoadDressings.Work> road, Predicate<ResourceId> pay) {
        return lay(road, pay, at -> false, at -> { });
    }

    /**
     * As above, for a road that remembers what it laid: a block it laid before ({@code own}) may give
     * way to what it lays now (a timber bridge to a stone one), and each block laid is told
     * ({@code laid}).
     */
    public int lay(List<RoadDressings.Work> road, Predicate<ResourceId> pay, Predicate<BlockPos> own,
                   java.util.function.Consumer<BlockPos> laidDown) {
        if (!level.getGameRules().get(GameRules.MOB_GRIEFING)) {
            return 0;
        }
        int laid = 0;
        // A column with a block nobody could pay: nothing more of it is laid over the gap (a lantern on no post).
        var unpaid = new java.util.HashSet<Long>();
        for (var work : road) {
            var pos = LevelRoadWorks.pos(work);
            long column = net.minecraft.world.level.ChunkPos.asLong(work.x(), work.z());
            if (unpaid.contains(column) || !level.isPositionEntityTicking(pos) || !works.isToDo(work, own)) {
                continue;
            }
            if (!LevelRoadWorks.isFree(work) && !pay.test(work.item().orElseThrow())) {
                unpaid.add(column);
                continue;
            }
            if (works.apply(work, own)) {
                laid++;
                if (work.kind() != com.devscafe.citymustgrow.core.building.Placement.Kind.AIR) {
                    laidDown.accept(pos);
                }
            }
        }
        return laid;
    }

    /** Paves the road around one column; returns the number of blocks turned into path. */
    public int pave(RoadPoint point) {
        return pave(point, () -> false);
    }

    /**
     * Paves the road around one column, bridging water if {@code payPlank} pays for it (asked once
     * per column of deck); returns the number of blocks laid.
     */
    public int pave(RoadPoint point, BooleanSupplier payPlank) {
        if (!level.getGameRules().get(GameRules.MOB_GRIEFING)) {
            return 0;
        }
        if (isWater(point.x(), point.z())) {
            return bridge(point, payPlank);
        }
        return (int) WIDTH.stream().filter(offset -> paveColumn(point.x() + offset[0], point.z() + offset[1])).count();
    }

    /** Whether the column's top is water (a river the road crosses). */
    public boolean isWater(int x, int z) {
        var column = new BlockPos(x, 0, z);
        if (!level.isPositionEntityTicking(column)) {
            return false;
        }
        var top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column).below();
        return level.getBlockState(top).getFluidState().is(FluidTags.WATER);
    }

    /** A three-wide deck of planks on the water surface around the column, once paid. */
    private int bridge(RoadPoint point, BooleanSupplier payPlank) {
        var decks = WIDTH.stream()
                .map(offset -> level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        new BlockPos(point.x() + offset[0], 0, point.z() + offset[1])).below())
                .filter(top -> level.getBlockState(top).getFluidState().is(FluidTags.WATER))
                .toList();
        if (decks.isEmpty() || !payPlank.getAsBoolean()) {
            return 0;
        }
        return (int) decks.stream().filter(top -> level.setBlockAndUpdate(top, Blocks.OAK_PLANKS.defaultBlockState())).count();
    }

    private boolean paveColumn(int x, int z) {
        var column = new BlockPos(x, 0, z);
        if (!level.isPositionEntityTicking(column)) {
            return false;
        }
        var top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column).below();
        var cover = level.getBlockState(top.above());
        if (!SOIL.contains(level.getBlockState(top).getBlock()) || !TRAMPLED.contains(cover.getBlock())) {
            return false;
        }
        if (!cover.isAir()) {
            level.removeBlock(top.above(), false);
        }
        return level.setBlockAndUpdate(top, Blocks.DIRT_PATH.defaultBlockState());
    }
}
