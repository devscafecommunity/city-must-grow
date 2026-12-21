package com.devscafe.citymustgrow.common.planning;

import com.devscafe.citymustgrow.api.ClaimArea;
import com.devscafe.citymustgrow.api.ClaimKind;
import com.devscafe.citymustgrow.api.Claims;
import com.devscafe.citymustgrow.common.work.StreetsSavedData;
import com.devscafe.citymustgrow.core.planning.Terrain;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The ground of a {@link ServerLevel} as {@link Terrain}. The top of a column is the highest
 * motion-blocking block ignoring leaves (grass and flowers do not count, tree trunks and buildings
 * do). Natural ground is buildable; water is water; lava is lava (no lot near it, R2.3); a village
 * path or road is a way (lots beside it are preferred, R2.4), and so is its paved main street
 * ({@link StreetsSavedData}); the trunk of a wild tree on natural ground is a tree, built on
 * once the builder fells it; a slab lying in the bottom half of its block ({@link #isFlatStep})
 * is flat, walkable ground like the block under it, not an obstacle (player feedback: slabs and
 * grass got in the way of a lot's own ground reading); everything else (beams, planks, player
 * builds) and unloaded columns are blocked. So is ground inside a vanilla
 * structure that is not a village, and ground a claim check protects.
 */
public final class LevelTerrain implements Terrain {

    private static final List<TagKey<Block>> NATURAL_GROUND = List.of(
            BlockTags.DIRT, BlockTags.SAND, BlockTags.BASE_STONE_OVERWORLD, BlockTags.TERRACOTTA,
            BlockTags.SNOW, BlockTags.ICE);

    /** What village streets are made of: vanilla's paths and the footpaths this mod lays. */
    private static final List<Block> WAYS = List.of(Blocks.DIRT_PATH);

    /** A trunk is followed this far up or down. */
    private static final int MAX_TRUNK = 32;

    private final ServerLevel level;
    private final StreetsSavedData streets;

    public LevelTerrain(ServerLevel level) {
        this.level = level;
        this.streets = StreetsSavedData.of(level);
    }

    @Override
    public Column column(int x, int z) {
        var surface = new BlockPos(x, 0, z);
        if (!level.isLoaded(surface)) {
            return new Column(level.getMinY(), Surface.BLOCKED);
        }
        var top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, surface).below();
        var state = level.getBlockState(top);
        if (othersOwn(top)) {
            return new Column(top.getY(), Surface.BLOCKED);
        }
        // A village's paved street is gravel or cobbles to look at: it remembers which are its street.
        if (streets.isStreet(top) && StreetsSavedData.isPaving(state)) {
            return new Column(top.getY(), Surface.WAY);
        }
        if (state.is(BlockTags.LOGS)) {
            return tree(top, state);
        }
        if (isFlatStep(state)) {
            return new Column(top.getY(), Surface.BUILDABLE);
        }
        return new Column(top.getY(), surfaceOf(state));
    }

    /** A slab resting in the bottom half of its block, dry: flat, occupable ground like the block under it. */
    public static boolean isFlatStep(BlockState state) {
        return state.getBlock() instanceof SlabBlock && state.getValue(SlabBlock.TYPE) == SlabType.BOTTOM
                && state.getFluidState().isEmpty();
    }

    /** The trunk of a tree at {@code top}: a wild one on natural ground is a {@link Surface#TREE}; a beam is something built. */
    private Column tree(BlockPos top, BlockState state) {
        var wood = state.getBlock();
        var foot = top;
        while (level.getBlockState(foot.below()).is(wood) && top.getY() - foot.getY() < MAX_TRUNK) {
            foot = foot.below();
        }
        var ground = foot.below();
        boolean natural = surfaceOf(level.getBlockState(ground)) == Surface.BUILDABLE;
        return natural && isWild(foot, wood) ? new Column(ground.getY(), Surface.TREE) : new Column(top.getY(), Surface.BLOCKED);
    }

    /** Whether some log up the trunk from {@code foot} touches leaves that grew there (no player placed them). */
    private boolean isWild(BlockPos foot, Block wood) {
        for (var log = foot; level.getBlockState(log).is(wood) && log.getY() - foot.getY() <= MAX_TRUNK; log = log.above()) {
            for (var direction : Direction.values()) {
                var near = level.getBlockState(log.relative(direction));
                if (near.is(BlockTags.LEAVES) && near.hasProperty(LeavesBlock.PERSISTENT) && !near.getValue(LeavesBlock.PERSISTENT)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Ground that is not the village's to build on: part of a vanilla structure other than a
     * village (a temple, a mine, an ancient city...), or a place a claim check protects.
     */
    private boolean othersOwn(BlockPos pos) {
        var structure = level.structureManager().getStructureWithPieceAt(pos,
                holder -> !holder.is(StructureTags.VILLAGE));
        if (structure.isValid()) {
            return true;
        }
        return !Claims.allowed(ClaimKind.BUILD_LOT,
                ClaimArea.block(level.dimension().identifier().toString(), pos.getX(), pos.getY(), pos.getZ()));
    }

    private static Surface surfaceOf(BlockState state) {
        if (state.getFluidState().is(FluidTags.WATER)) {
            return Surface.WATER;
        }
        if (state.getFluidState().is(FluidTags.LAVA)) {
            return Surface.LAVA;
        }
        if (WAYS.stream().anyMatch(state::is)) {
            return Surface.WAY;
        }
        boolean natural = state.is(Blocks.GRAVEL) || NATURAL_GROUND.stream().anyMatch(state::is);
        return natural && state.getFluidState().isEmpty() ? Surface.BUILDABLE : Surface.BLOCKED;
    }
}
