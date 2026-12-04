package com.devscafe.citymustgrow.common.planning;

import com.devscafe.citymustgrow.core.planning.Terrain;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The ground of a {@link ServerLevel} as {@link Terrain}. The top of a column is the highest
 * motion-blocking block ignoring leaves (grass and flowers do not count, tree trunks and buildings
 * do). Natural ground is buildable; water is water; everything else (lava, logs, planks, roads,
 * village paths, player builds) and unloaded columns are blocked.
 */
public final class LevelTerrain implements Terrain {

    private static final List<TagKey<Block>> NATURAL_GROUND = List.of(
            BlockTags.DIRT, BlockTags.SAND, BlockTags.BASE_STONE_OVERWORLD, BlockTags.TERRACOTTA,
            BlockTags.SNOW, BlockTags.ICE);

    private final ServerLevel level;

    public LevelTerrain(ServerLevel level) {
        this.level = level;
    }

    @Override
    public Column column(int x, int z) {
        var surface = new BlockPos(x, 0, z);
        if (!level.isLoaded(surface)) {
            return new Column(level.getMinY(), Surface.BLOCKED);
        }
        var top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, surface).below();
        var state = level.getBlockState(top);
        return new Column(top.getY(), surfaceOf(state));
    }

    private static Surface surfaceOf(BlockState state) {
        if (state.getFluidState().is(FluidTags.WATER)) {
            return Surface.WATER;
        }
        boolean natural = state.is(Blocks.GRAVEL) || NATURAL_GROUND.stream().anyMatch(state::is);
        return natural && state.getFluidState().isEmpty() ? Surface.BUILDABLE : Surface.BLOCKED;
    }
}
