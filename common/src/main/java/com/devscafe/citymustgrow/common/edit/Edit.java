package com.devscafe.citymustgrow.common.edit;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;

/**
 * One edit of the world being made: every block it writes is remembered as it was, so the whole
 * of it is one {@link Change} to undo.
 *
 * <p>Blocks are written as they are given: nothing drops, nothing falls, no neighbour reshapes
 * itself and a container is not emptied on the ground. {@link #settle()} then joins what was
 * written to what stands beside it (fences, walls, panes, stairs), which is what whoever sets a
 * row of fences expects; a paste or an undo does not settle, and puts back exactly what was there.
 */
public final class Edit {

    /** Shown to the players, and nothing else: no drops, no shape updates, no block entity or placement side effects. */
    static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_SKIP_ALL_SIDEEFFECTS;

    private final ServerLevel level;
    private final Map<BlockPos, Was> touched = new LinkedHashMap<>();

    private record Was(BlockState state, Optional<CompoundTag> data) {
    }

    public Edit(ServerLevel level) {
        this.level = Objects.requireNonNull(level, "level");
    }

    /** Writes {@code state} at {@code pos}; outside the world's height nothing is written. */
    public void set(BlockPos pos, BlockState state) {
        set(pos, state, Optional.empty());
    }

    /** As {@link #set(BlockPos, BlockState)}, with what the block holds (a chest's goods, a sign's text). */
    public void set(BlockPos pos, BlockState state, Optional<CompoundTag> data) {
        if (level.isOutsideBuildHeight(pos)) {
            return;
        }
        var at = pos.immutable();
        remember(at);
        write(level, at, state, data);
    }

    private void remember(BlockPos at) {
        touched.computeIfAbsent(at, first -> new Was(level.getBlockState(first), dataAt(level, first)));
    }

    /**
     * Joins what was written to its neighbours, and the neighbours to it: each takes the shape
     * its surroundings give it, as long as it stays the same block (a torch with nothing to hang
     * from stays where it was put).
     */
    public void settle() {
        var written = new ArrayList<>(touched.keySet());
        var beside = new LinkedHashSet<BlockPos>();
        for (var at : written) {
            shape(at);
            for (var side : Direction.values()) {
                var neighbour = at.relative(side);
                if (!touched.containsKey(neighbour) && !level.isOutsideBuildHeight(neighbour) && level.isLoaded(neighbour)) {
                    beside.add(neighbour);
                }
            }
        }
        beside.forEach(this::shape);
    }

    private void shape(BlockPos at) {
        var now = level.getBlockState(at);
        if (now.isAir()) {
            return;
        }
        var shaped = Block.updateFromNeighbourShapes(now, level, at);
        if (shaped != now && shaped.is(now.getBlock())) {
            remember(at);
            level.setBlock(at, shaped, FLAGS);
        }
    }

    /** What this edit changed, to undo and redo; blocks written as they already were are left out. */
    public Change finish() {
        var cells = new ArrayList<Change.Cell>();
        touched.forEach((at, was) -> {
            var now = level.getBlockState(at);
            var data = dataAt(level, at);
            if (now != was.state() || !data.equals(was.data())) {
                cells.add(new Change.Cell(at, was.state(), was.data(), now, data));
            }
        });
        return new Change(level.dimension(), List.copyOf(cells));
    }

    /** What the block at {@code pos} holds, if it holds anything. */
    static Optional<CompoundTag> dataAt(ServerLevel level, BlockPos pos) {
        return Optional.ofNullable(level.getBlockEntity(pos)).map(entity -> entity.saveWithoutMetadata(level.registryAccess()));
    }

    static void write(ServerLevel level, BlockPos pos, BlockState state, Optional<CompoundTag> data) {
        level.setBlock(pos, state, FLAGS);
        var entity = level.getBlockEntity(pos);
        if (data.isPresent() && entity != null) {
            entity.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), data.get()));
            entity.setChanged();
            level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        }
    }
}
