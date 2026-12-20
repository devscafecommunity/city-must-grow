package com.devscafe.citymustgrow.common.cartography;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Lays a column of a road the governor drew (decision mao-do-cartografo): natural soil at the
 * surface becomes a path, a plant on it is cleared. Anything else is left as it is: water, stone,
 * sand, and above all anything someone built. The road goes over the ground as it is, no digging.
 */
final class RoadLaying {

    /** What a column came to. */
    enum Result {
        /** Trodden into path. */
        LAID,
        /** Not soil, or something stands on it: left as it is, and the road goes on. */
        SKIPPED,
        /** Its chunk is not loaded: tried again later. */
        LATER
    }

    /** The natural soil a road is trodden into. */
    static final Set<Block> SOIL = Set.of(Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.COARSE_DIRT, Blocks.PODZOL, Blocks.MYCELIUM,
            Blocks.ROOTED_DIRT);

    private RoadLaying() {
    }

    static Result lay(ServerLevel level, Position column) {
        var pos = new BlockPos(column.x(), column.y(), column.z());
        if (!level.isLoaded(pos)) {
            return Result.LATER;
        }
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.x(), column.z()) - 1;
        var ground = new BlockPos(column.x(), top, column.z());
        var above = ground.above();
        var cover = level.getBlockState(above);
        if (level.getBlockState(ground).is(Blocks.DIRT_PATH)) {
            return Result.SKIPPED;
        }
        if (!SOIL.contains(level.getBlockState(ground).getBlock()) || !(cover.isAir() || cover.canBeReplaced())
                || !cover.getFluidState().isEmpty()) {
            return Result.SKIPPED;
        }
        if (!cover.isAir()) {
            level.setBlock(above, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
        level.setBlock(ground, Blocks.DIRT_PATH.defaultBlockState(), Block.UPDATE_ALL);
        return Result.LAID;
    }
}
