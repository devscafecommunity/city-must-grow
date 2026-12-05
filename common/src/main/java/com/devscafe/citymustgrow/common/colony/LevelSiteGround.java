package com.devscafe.citymustgrow.common.colony;

import com.devscafe.citymustgrow.common.planning.LevelTerrain;
import com.devscafe.citymustgrow.core.colony.SiteGround;
import com.devscafe.citymustgrow.core.planning.Terrain;
import com.devscafe.citymustgrow.core.village.Position;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * {@link SiteGround} over a level: a colony site is ready to be judged only when every chunk
 * around it is loaded (nothing is ever force-loaded), and its bell goes on the ground there.
 */
public final class LevelSiteGround implements SiteGround {

    /** Chunks around the site's chunk that must be loaded: the lot planner's reach. */
    public static final int CHUNKS = 4;

    private final ServerLevel level;
    private final LevelTerrain terrain;

    public LevelSiteGround(ServerLevel level) {
        this.level = level;
        this.terrain = new LevelTerrain(level);
    }

    @Override
    public boolean loaded(Position center) {
        int chunkX = center.x() >> 4;
        int chunkZ = center.z() >> 4;
        for (int dx = -CHUNKS; dx <= CHUNKS; dx++) {
            for (int dz = -CHUNKS; dz <= CHUNKS; dz++) {
                if (!level.hasChunk(chunkX + dx, chunkZ + dz)) {
                    return false;
                }
            }
        }
        return true;
    }

    @Override
    public Terrain terrain() {
        return terrain;
    }

    @Override
    public Position anchor(Position center) {
        var bell = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(center.x(), 0, center.z()));
        level.setBlockAndUpdate(bell, Blocks.BELL.defaultBlockState());
        return new Position(bell.getX(), bell.getY(), bell.getZ());
    }
}
