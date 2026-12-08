package com.devscafe.citymustgrow.common.colony;

import com.devscafe.citymustgrow.common.world.LandscapeClassifier;
import com.devscafe.citymustgrow.core.colony.SiteProbe;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BuiltinStructureSets;

/**
 * {@link SiteProbe} over a level's world generator (R2.25): heights, biomes and structure
 * placements are computed from the noise and the seed, so asking never loads or generates a chunk.
 *
 * <p>Heights and biomes are exact (what the generator will build). Water is read from the same
 * noise (a column whose surface lies above its floor is flooded). Wood, stone and farmable soil are
 * judged from the biome only: the real land is checked when the colony is materialized (R2.32).
 */
public final class LevelSiteProbe implements SiteProbe {

    /** Chunks around a site that must hold no vanilla structure. */
    private static final int STRUCTURE_CHUNKS = 2;
    private static final int WATER_RING_POINTS = 8;
    /** Surface this far above sea level is a peak, whatever the biome says. */
    private static final int PEAK_ABOVE_SEA = 70;

    private final ServerLevel level;
    private final Map<Long, List<Position>> villageCache = new HashMap<>();

    public LevelSiteProbe(ServerLevel level) {
        this.level = level;
    }

    private int surface(int x, int z, Heightmap.Types type) {
        var chunks = level.getChunkSource();
        return chunks.getGenerator().getBaseHeight(x, z, type, level, chunks.randomState());
    }

    private Holder<Biome> biome(int x, int z) {
        var chunks = level.getChunkSource();
        int y = surface(x, z, Heightmap.Types.WORLD_SURFACE_WG);
        return chunks.getGenerator().getBiomeSource().getNoiseBiome(x >> 2, y >> 2, z >> 2, chunks.randomState().sampler());
    }

    @Override
    public Column column(int x, int z) {
        int height = surface(x, z, Heightmap.Types.WORLD_SURFACE_WG);
        var biome = biome(x, z);
        return new Column(height, LandscapeClassifier.classify(biome), biome.is(BiomeTags.IS_OCEAN),
                biome.is(BiomeTags.IS_RIVER), height > level.getSeaLevel() + PEAK_ABOVE_SEA);
    }

    private boolean flooded(int x, int z) {
        return surface(x, z, Heightmap.Types.WORLD_SURFACE_WG) > surface(x, z, Heightmap.Types.OCEAN_FLOOR_WG);
    }

    @Override
    public Nearby nearby(int x, int z, int radius) {
        boolean water = flooded(x, z);
        for (int ring = 1; ring <= 2 && !water; ring++) {
            for (int i = 0; i < WATER_RING_POINTS && !water; i++) {
                double turn = 2 * Math.PI * i / WATER_RING_POINTS;
                int reach = radius * ring / 2;
                water = flooded(x + (int) Math.round(Math.cos(turn) * reach), z + (int) Math.round(Math.sin(turn) * reach));
            }
        }
        var landscape = LandscapeClassifier.classify(biome(x, z));
        boolean trees = landscape != Landscape.DESERT && landscape != Landscape.BADLANDS && landscape != Landscape.MOUNTAIN && landscape != Landscape.COAST;
        boolean soil = trees;
        return new Nearby(water, trees, landscape != Landscape.COAST, soil);
    }

    @Override
    public boolean structureNear(int x, int z) {
        var state = level.getChunkSource().getGeneratorState();
        int chunkX = x >> 4;
        int chunkZ = z >> 4;
        for (var set : state.possibleStructureSets()) {
            for (int dx = -STRUCTURE_CHUNKS; dx <= STRUCTURE_CHUNKS; dx++) {
                for (int dz = -STRUCTURE_CHUNKS; dz <= STRUCTURE_CHUNKS; dz++) {
                    if (set.value().placement().isStructureChunk(state, chunkX + dx, chunkZ + dz)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** The vanilla villages the world's seed puts within {@code radius}, found by the placement math alone (R2.18). */
    @Override
    public List<Position> vanillaVillagesWithin(Position center, int radius) {
        long key = center.seedKey() * 31 + radius;
        return villageCache.computeIfAbsent(key, ignored -> compute(center, radius));
    }

    private List<Position> compute(Position center, int radius) {
        var state = level.getChunkSource().getGeneratorState();
        var placements = state.possibleStructureSets().stream()
                .filter(set -> set.is(BuiltinStructureSets.VILLAGES))
                .map(set -> set.value().placement())
                .toList();
        var found = new ArrayList<Position>();
        int span = radius / 16 + 1;
        int chunkX = center.x() >> 4;
        int chunkZ = center.z() >> 4;
        long limit = (long) radius * radius;
        for (var placement : placements) {
            for (int dx = -span; dx <= span; dx++) {
                for (int dz = -span; dz <= span; dz++) {
                    var spot = new Position(((chunkX + dx) << 4) + 8, level.getSeaLevel(), ((chunkZ + dz) << 4) + 8);
                    if (spot.horizontalDistanceSquared(center) <= limit
                            && placement.isStructureChunk(state, chunkX + dx, chunkZ + dz)) {
                        found.add(spot);
                    }
                }
            }
        }
        return List.copyOf(found);
    }
}
