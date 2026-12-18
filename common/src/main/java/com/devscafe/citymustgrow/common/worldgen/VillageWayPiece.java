package com.devscafe.citymustgrow.common.worldgen;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * Footpaths a generated village laid as it grew (its dry run's ways): each column trodden into a
 * dirt path on the ground the world has there once its terrain was shaped, a plank deck where the
 * column is water. Only natural ground is trodden: never a building's floor.
 */
public final class VillageWayPiece extends StructurePiece {

    private final int[] xs;
    private final int[] zs;

    VillageWayPiece(List<Position> columns) {
        super(GeneratedVillages.wayPiece(), 0, box(columns));
        this.xs = columns.stream().mapToInt(Position::x).toArray();
        this.zs = columns.stream().mapToInt(Position::z).toArray();
    }

    VillageWayPiece(StructurePieceSerializationContext context, CompoundTag tag) {
        super(GeneratedVillages.wayPiece(), tag);
        this.xs = tag.getIntArray("xs").orElse(new int[0]);
        this.zs = tag.getIntArray("zs").orElse(new int[0]);
    }

    private static BoundingBox box(List<Position> columns) {
        int minX = columns.stream().mapToInt(Position::x).min().orElse(0);
        int maxX = columns.stream().mapToInt(Position::x).max().orElse(0);
        int minZ = columns.stream().mapToInt(Position::z).min().orElse(0);
        int maxZ = columns.stream().mapToInt(Position::z).max().orElse(0);
        int minY = columns.stream().mapToInt(Position::y).min().orElse(0);
        int maxY = columns.stream().mapToInt(Position::y).max().orElse(0);
        return new BoundingBox(minX, minY - 2, minZ, maxX, maxY + 2, maxZ);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putIntArray("xs", xs);
        tag.putIntArray("zs", zs);
    }

    /** How many columns of way. */
    public int columns() {
        return xs.length;
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
                            BoundingBox chunk, ChunkPos chunkPos, BlockPos pivot) {
        for (int i = 0; i < xs.length; i++) {
            if (xs[i] < chunk.minX() || xs[i] > chunk.maxX() || zs[i] < chunk.minZ() || zs[i] > chunk.maxZ()) {
                continue;
            }
            var floor = new BlockPos(xs[i], level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, xs[i], zs[i]) - 1, zs[i]);
            var state = level.getBlockState(floor);
            if (!state.getFluidState().isEmpty()) {
                level.setBlock(floor, Blocks.OAK_PLANKS.defaultBlockState(), Block.UPDATE_CLIENTS);
            } else if (state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.DIRT) || state.is(Blocks.COARSE_DIRT)
                    || state.is(Blocks.PODZOL) || state.is(Blocks.SAND) || state.is(Blocks.RED_SAND) || state.is(Blocks.SNOW_BLOCK)) {
                level.setBlock(floor, Blocks.DIRT_PATH.defaultBlockState(), Block.UPDATE_CLIENTS);
                var above = floor.above();
                if (level.getBlockState(above).canBeReplaced() && level.getBlockState(above).getFluidState().isEmpty()) {
                    level.setBlock(above, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
    }
}
