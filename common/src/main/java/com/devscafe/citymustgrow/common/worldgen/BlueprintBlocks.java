package com.devscafe.citymustgrow.common.worldgen;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.building.LevelConstruction;
import com.devscafe.citymustgrow.core.building.Orientation;
import com.devscafe.citymustgrow.core.structure.Emission;
import com.devscafe.citymustgrow.core.village.Lot;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * A building the generator drew, set in the world by the worldgen: the blocks of its blueprint
 * turned and placed on its lot, only those that fall in the chunk being generated, and the ground
 * under its floor filled down to the land so it never stands on air. What every generated piece of a
 * village places its building with.
 */
final class BlueprintBlocks {

    /** How far under the floor the ground is filled at most, where the land falls away. */
    static final int FOUNDATION = 12;
    /** Recipes whose block states have been read, the most recent kept: worldgen asks from many threads. */
    private static final int READ_KEPT = 64;
    private static final Map<ResourceId, List<BlockState>> READ = Collections.synchronizedMap(
            new LinkedHashMap<ResourceId, List<BlockState>>(READ_KEPT, 0.75F, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<ResourceId, List<BlockState>> eldest) {
                    return size() > READ_KEPT;
                }
            });

    private BlueprintBlocks() {
    }

    /** Places the part of {@code emission}'s building on {@code lot}, turned {@code rotation}, that falls in {@code chunk}. */
    static void place(WorldGenLevel level, BoundingBox chunk, Emission emission, Lot lot, int rotation) {
        place(level, chunk, emission.blueprint(), states(emission), lot, rotation);
    }

    /** As above, for a blueprint and the block states its palette indexes (a template's, as a builder reads it). */
    static void place(WorldGenLevel level, BoundingBox chunk, com.devscafe.citymustgrow.core.building.Blueprint blueprint,
                      List<BlockState> states, Lot lot, int rotation) {
        var floor = new ArrayList<BlockPos>();
        for (var placement : blueprint.placements()) {
            var at = Orientation.place(lot, blueprint, rotation, placement);
            var pos = new BlockPos(at.x(), at.y(), at.z());
            if (!chunk.isInside(pos)) {
                continue;
            }
            var state = switch (placement.kind()) {
                case AIR -> Blocks.AIR.defaultBlockState();
                case FILL -> Blocks.DIRT.defaultBlockState();
                case FOUNDATION -> Blocks.COBBLESTONE.defaultBlockState();
                case SOLID, DETAIL -> LevelConstruction.turned(states.get(placement.state()), rotation);
            };
            level.setBlock(pos, state, Block.UPDATE_CLIENTS);
            // A block that may hold a block entity and has none in this state (a forge station that keeps
            // nothing): generation leaves a pending one the chunk later fails to load, with a warning.
            if (state.getBlock() instanceof net.minecraft.world.level.block.EntityBlock holder
                    && holder.newBlockEntity(pos, state) == null) {
                level.getChunk(pos).removeBlockEntity(pos);
            }
            if (placement.y() == 0 && placement.kind().builds()) {
                floor.add(pos);
            }
        }
        floor.forEach(pos -> fillDown(level, pos.below(), chunk));
    }

    /** Fills the ground under a floor block down to the land, so the building does not stand on air. */
    private static void fillDown(WorldGenLevel level, BlockPos from, BoundingBox chunk) {
        var pos = from.mutable();
        for (int i = 0; i < FOUNDATION && chunk.isInside(pos); i++) {
            var state = level.getBlockState(pos);
            if (!state.canBeReplaced() && state.getFluidState().isEmpty()) {
                return;
            }
            level.setBlock(pos, Blocks.DIRT.defaultBlockState(), Block.UPDATE_CLIENTS);
            pos.move(0, -1, 0);
        }
    }

    /** The recipe's block states, read as the game writes them (no server needed: the blocks are built in). */
    static List<BlockState> states(Emission emission) {
        return READ.computeIfAbsent(emission.blueprint().id(), id -> emission.states().stream().map(written -> {
            try {
                return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, written, false).blockState();
            } catch (CommandSyntaxException e) {
                throw new IllegalStateException("the building " + id + " asks for " + written, e);
            }
        }).toList());
    }
}
