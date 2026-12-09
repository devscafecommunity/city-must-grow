package com.devscafe.citymustgrow.common.edit;

import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** What one edit changed: each block as it was and as it became, in the dimension it was made in. */
public record Change(ResourceKey<Level> dimension, List<Cell> cells) {

    /** One block: its state and what it held, before and after. */
    public record Cell(BlockPos pos, BlockState before, Optional<CompoundTag> beforeData, BlockState after,
                       Optional<CompoundTag> afterData) {
    }

    public boolean isEmpty() {
        return cells.isEmpty();
    }

    public int size() {
        return cells.size();
    }

    /** Puts every block back as it was. Last written, first put back. */
    public void undo(ServerLevel level) {
        for (int index = cells.size() - 1; index >= 0; index--) {
            var cell = cells.get(index);
            Edit.write(level, cell.pos(), cell.before(), cell.beforeData());
        }
    }

    /** Makes the change again. */
    public void redo(ServerLevel level) {
        for (var cell : cells) {
            Edit.write(level, cell.pos(), cell.after(), cell.afterData());
        }
    }
}
