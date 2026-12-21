package com.devscafe.citymustgrow.common.worldgen;

import com.devscafe.citymustgrow.core.planning.Terrain;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;

/**
 * The land as the world's generator shapes it, before anything stands on it (no trees, no
 * buildings): what a generated village's dry run plans on. Read every {@link #STEP} blocks, each
 * sample once (the generator's noise is costly), and the heights between them drawn as a plane; a
 * column is water or lava as its nearest sample is. The structure's terrain adaptation shapes the
 * ground round the buildings, and the village repairs what is amiss once it lives.
 */
final class NoiseTerrain implements Terrain {

    /** Blocks between two samples. */
    static final int STEP = 4;

    private final ChunkGenerator generator;
    private final RandomState random;
    private final LevelHeightAccessor height;
    private final int minX;
    private final int minZ;
    private final int samples;
    private final int[] heights;
    private final byte[] surfaces;

    /** The land within {@code reach} blocks of ({@code x}, {@code z}); past it, read as it is asked. */
    NoiseTerrain(ChunkGenerator generator, RandomState random, LevelHeightAccessor height, int x, int z, int reach) {
        this.generator = generator;
        this.random = random;
        this.height = height;
        this.samples = (2 * reach) / STEP + 2;
        this.minX = x - reach;
        this.minZ = z - reach;
        this.heights = new int[samples * samples];
        this.surfaces = new byte[samples * samples];
    }

    @Override
    public Column column(int x, int z) {
        int gx = Math.floorDiv(x - minX, STEP);
        int gz = Math.floorDiv(z - minZ, STEP);
        if (gx < 0 || gz < 0 || gx + 1 >= samples || gz + 1 >= samples) {
            return read(x, z);
        }
        double fx = (double) (x - minX - gx * STEP) / STEP;
        double fz = (double) (z - minZ - gz * STEP) / STEP;
        int h00 = sample(gx, gz);
        int h10 = sample(gx + 1, gz);
        int h01 = sample(gx, gz + 1);
        int h11 = sample(gx + 1, gz + 1);
        double top = h00 * (1 - fx) * (1 - fz) + h10 * fx * (1 - fz) + h01 * (1 - fx) * fz + h11 * fx * fz;
        int nx = fx < 0.5 ? gx : gx + 1;
        int nz = fz < 0.5 ? gz : gz + 1;
        sample(nx, nz);
        return new Column((int) Math.round(top), Surface.values()[surfaces[nx + nz * samples] - 1]);
    }

    private int sample(int gx, int gz) {
        int index = gx + gz * samples;
        if (surfaces[index] == 0) {
            var read = read(minX + gx * STEP, minZ + gz * STEP);
            heights[index] = read.groundY();
            surfaces[index] = (byte) (1 + read.surface().ordinal());
        }
        return heights[index];
    }

    /** One column, as the generator makes it. */
    private Column read(int x, int z) {
        // The highest block of the column (the land's top, as the live world's terrain reads it).
        int surface = generator.getFirstOccupiedHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, height, random);
        var top = generator.getBaseColumn(x, z, height, random).getBlock(surface);
        var fluid = top.getFluidState();
        var kind = fluid.isEmpty() ? Surface.BUILDABLE
                : fluid.is(net.minecraft.tags.FluidTags.LAVA) ? Surface.LAVA : Surface.WATER;
        return new Column(surface, kind);
    }
}
