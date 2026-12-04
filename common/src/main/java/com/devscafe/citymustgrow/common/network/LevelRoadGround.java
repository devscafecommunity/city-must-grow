package com.devscafe.citymustgrow.common.network;

import com.devscafe.citymustgrow.core.network.RoadGround;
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
 * The ground of a {@link ServerLevel} as a road planner sees it. The top of a column is the
 * highest motion-blocking block ignoring leaves. Natural ground and existing paths are open; any
 * water can be bridged (a river), lava never; everything else (buildings, logs, crops) is rough. Unloaded columns are
 * unknown: never loaded just to plan a road.
 */
public final class LevelRoadGround implements RoadGround {

    private static final List<TagKey<Block>> NATURAL_GROUND = List.of(
            BlockTags.DIRT, BlockTags.SAND, BlockTags.BASE_STONE_OVERWORLD, BlockTags.TERRACOTTA,
            BlockTags.SNOW, BlockTags.ICE);

    private final ServerLevel level;

    public LevelRoadGround(ServerLevel level) {
        this.level = level;
    }

    @Override
    public Cell cell(int x, int z) {
        var column = new BlockPos(x, 0, z);
        if (!level.isLoaded(column)) {
            return new Cell(level.getMinY(), Ground.UNKNOWN);
        }
        var top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column).below();
        return new Cell(top.getY(), groundOf(level.getBlockState(top)));
    }

    static Ground groundOf(BlockState state) {
        if (!state.getFluidState().isEmpty()) {
            return state.getFluidState().is(FluidTags.WATER) ? Ground.WATER : Ground.LAVA;
        }
        boolean open = state.is(Blocks.DIRT_PATH) || state.is(Blocks.GRAVEL) || NATURAL_GROUND.stream().anyMatch(state::is);
        return open ? Ground.OPEN : Ground.ROUGH;
    }
}
