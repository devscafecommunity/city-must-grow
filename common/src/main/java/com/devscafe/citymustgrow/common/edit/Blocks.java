package com.devscafe.citymustgrow.common.edit;

import com.devscafe.citymustgrow.core.edit.Box;
import com.devscafe.citymustgrow.core.village.Position;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** Between the editor's own positions and the game's. */
final class Blocks {

    private Blocks() {
    }

    static BlockPos pos(Position at) {
        return new BlockPos(at.x(), at.y(), at.z());
    }

    static Position position(BlockPos pos) {
        return new Position(pos.getX(), pos.getY(), pos.getZ());
    }

    /** Whether every chunk under the box is loaded: an edit never reaches into the unloaded world. */
    static boolean loaded(ServerLevel level, Box box) {
        for (int chunkX = box.min().x() >> 4; chunkX <= box.max().x() >> 4; chunkX++) {
            for (int chunkZ = box.min().z() >> 4; chunkZ <= box.max().z() >> 4; chunkZ++) {
                if (!level.hasChunk(chunkX, chunkZ)) {
                    return false;
                }
            }
        }
        return true;
    }
}
