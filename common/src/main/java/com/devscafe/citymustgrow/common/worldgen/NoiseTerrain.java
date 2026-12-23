package com.devscafe.citymustgrow.common.worldgen;

import com.devscafe.citymustgrow.core.planning.Terrain;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;

/**
 * The land as the world's generator shapes it, before anything stands on it (no trees, no
 * buildings): what a generated village's dry run plans on. Read every {@link #STEP} blocks, each
 * sample once (the generator's noise is costly) and by the {@link #probe} of its density, never by
 * making a column, and the heights between them drawn as a plane; a
 * column is water or lava as its nearest sample is. The structure's terrain adaptation shapes the
 * ground round the buildings, and the village repairs what is amiss once it lives.
 */
public final class NoiseTerrain implements Terrain {

    /**
     * How far the land's top lies above the preliminary surface (the top of the 8-block cell where
     * the density without its jagged part turns solid): measured against real columns on 576 points,
     * the median land lay 13 blocks above it, 8 in 10 within some 6 blocks of that.
     */
    static final int SKETCH_LIFT = 13;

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
        // The probe, not the column the generator makes: measured some twenty times cheaper and within two
        // blocks nine times in ten, and reading the land was nearly all a village's growing cost (playtest
        // 2026-12-22: 6 to 40 s a village). The structure's terrain adaptation fits the ground to what is built.
        return probe(generator, random, height, x, z);
    }

    /**
     * One column of {@code generator}'s land as its noise router sketches it, without making the
     * column: the preliminary surface the game itself uses to tell where the land is (no caves, no
     * jagged peaks, no lakes above the sea), and water wherever that lies under the sea. Some
     * thousand times cheaper than {@link #read} (measured: microseconds against milliseconds), which is
     * what lets a village's site be planned from the seed over a whole region. A generator that is
     * not made of noise (a flat world) has cheap columns and is read as it is.
     */
    static Column sketch(ChunkGenerator generator, RandomState random, LevelHeightAccessor height, int x, int z) {
        if (!(generator instanceof net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator)) {
            return read(generator, random, height, x, z);
        }
        int top = net.minecraft.util.Mth.floor(random.router().preliminarySurfaceLevel()
                .compute(new net.minecraft.world.level.levelgen.DensityFunction.SinglePointContext(x, 0, z))) + SKETCH_LIFT - 1;
        return new Column(top, top < generator.getSeaLevel() - 1 ? Surface.WATER : Surface.BUILDABLE);
    }

    /**
     * One column of {@code generator}'s land read from its final density at single points, without
     * making the column: from where the sketch puts the land, up or down two blocks at a time to
     * where solid meets air, then to the very block. The game shapes its land by interpolating that
     * same density between the corners of 4 x 8 x 4 cells, so this is the land within a block or two;
     * water is wherever the top lies under the sea (lakes the aquifers leave above it are not seen).
     * Some ten times cheaper than {@link #read}.
     */
    public static Column probe(ChunkGenerator generator, RandomState random, LevelHeightAccessor height, int x, int z) {
        if (!(generator instanceof net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator)) {
            return read(generator, random, height, x, z);
        }
        var density = random.router().finalDensity();
        int lowest = height.getMinY();
        int highest = lowest + height.getHeight() - 1;
        int y = Math.clamp(sketch(generator, random, height, x, z).groundY(), lowest, highest);
        if (solid(density, x, y, z)) {
            while (y + PROBE_STEP <= highest && solid(density, x, y + PROBE_STEP, z)) {
                y += PROBE_STEP;
            }
        } else {
            do {
                y -= PROBE_STEP;
            } while (y > lowest && !solid(density, x, y, z));
        }
        // y is solid (or the bottom) and y + PROBE_STEP is air: the top is y or the block above it.
        if (y < highest && solid(density, x, y + 1, z)) {
            y++;
        }
        return new Column(y, y < generator.getSeaLevel() - 1 ? Surface.WATER : Surface.BUILDABLE);
    }

    /** Blocks {@link #probe} steps by until solid meets air. */
    static final int PROBE_STEP = 2;

    private static boolean solid(net.minecraft.world.level.levelgen.DensityFunction density, int x, int y, int z) {
        return density.compute(new net.minecraft.world.level.levelgen.DensityFunction.SinglePointContext(x, y, z)) > 0;
    }

    /** The three readings of one column, for {@code debug isolation calibrate}: the real one, the sketch, the probe. */
    public static Column[] readings(ChunkGenerator generator, RandomState random, LevelHeightAccessor height, int x, int z, long[] nanos) {
        long began = System.nanoTime();
        var real = read(generator, random, height, x, z);
        long one = System.nanoTime();
        var sketch = sketch(generator, random, height, x, z);
        long two = System.nanoTime();
        var probe = probe(generator, random, height, x, z);
        long three = System.nanoTime();
        nanos[0] += one - began;
        nanos[1] += two - one;
        nanos[2] += three - two;
        return new Column[] {real, sketch, probe};
    }

    /** One column of {@code generator}'s land: its highest block, and what lies on it. */
    public static Column read(ChunkGenerator generator, RandomState random, LevelHeightAccessor height, int x, int z) {
        // The highest block of the column (the land's top, as the live world's terrain reads it).
        // Read from the column alone: asking the generator for the height as well costs its noise twice.
        var column = generator.getBaseColumn(x, z, height, random);
        int lowest = height.getMinY();
        int surface = lowest + height.getHeight() - 1;
        while (surface > lowest && column.getBlock(surface).isAir()) {
            surface--;
        }
        var top = column.getBlock(surface);
        var fluid = top.getFluidState();
        var kind = fluid.isEmpty() ? Surface.BUILDABLE
                : fluid.is(net.minecraft.tags.FluidTags.LAVA) ? Surface.LAVA : Surface.WATER;
        return new Column(surface, kind);
    }
}
