package com.devscafe.citymustgrow.common.network;

import com.devscafe.citymustgrow.core.network.RoadPoint;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Lays roads in the world as vanilla {@code dirt_path}, three blocks wide, the way a shovel would:
 * only on natural soil (grass, dirt...) whose top is open to the sky or covered by short grass or
 * ferns, which are trampled. Anything else on the way (a house, a field, stone, water) is left as
 * it is and the road simply has a gap there. Acts only in entity-ticking chunks (a player is near)
 * and only while {@code mob_griefing} is on.
 */
public final class LevelRoads {

    private static final Set<Block> SOIL = Set.of(Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.COARSE_DIRT,
            Blocks.PODZOL, Blocks.MYCELIUM, Blocks.ROOTED_DIRT);
    private static final Set<Block> TRAMPLED = Set.of(Blocks.AIR, Blocks.SHORT_GRASS, Blocks.FERN);
    /** The column and its four neighbours: a three-wide road whichever way it runs. */
    private static final List<int[]> WIDTH = List.of(new int[] {0, 0}, new int[] {1, 0}, new int[] {-1, 0},
            new int[] {0, 1}, new int[] {0, -1});

    private final ServerLevel level;

    public LevelRoads(ServerLevel level) {
        this.level = level;
    }

    /** Paves the road around one column; returns the number of blocks turned into path. */
    public int pave(RoadPoint point) {
        if (!level.getGameRules().get(GameRules.MOB_GRIEFING)) {
            return 0;
        }
        return (int) WIDTH.stream().filter(offset -> paveColumn(point.x() + offset[0], point.z() + offset[1])).count();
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
