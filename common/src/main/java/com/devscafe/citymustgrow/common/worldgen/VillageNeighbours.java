package com.devscafe.citymustgrow.common.worldgen;

import com.devscafe.citymustgrow.core.village.Isolation;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;

/**
 * Where the world would put its villages round one, from the seed alone (playtest 2026-12-20: a
 * village's level by how remote it stands): the game's own placement of the structure set the
 * village is of ({@link RandomSpreadStructurePlacement}, one start per cell of its spacing) and the
 * biome the seed gives each start ({@code BiomeSource} with the climate sampler). No chunk is
 * generated or loaded, so the look reaches far past any render distance, and every thread and every
 * player sees the same neighbours. A start whose biome takes none of the set's villages is none.
 *
 * <p>Each cell's answer is a function of the seed and the cell, kept ({@link #KEPT} cells, the most
 * recent): a region's villages are worked out once, whichever of them is generated first.
 */
public final class VillageNeighbours {

    /** How far round a village its neighbours are looked for, in blocks, unless the data pack says otherwise. */
    public static final int REACH = 1_536;
    /** Cells kept; a cell of the vanilla villages is 34 chunks a side, so this covers a world of ~70 km a side. */
    static final int KEPT = 16_384;

    private static final Map<Cell, Optional<Isolation.Spot>> CELLS = Collections.synchronizedMap(
            new LinkedHashMap<Cell, Optional<Isolation.Spot>>(256, 0.75F, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<Cell, Optional<Isolation.Spot>> eldest) {
                    return size() > KEPT;
                }
            });

    /** One cell of a placement in one world: the seed, the placement (the same object for the server's run), the cell. */
    private record Cell(long seed, RandomSpreadStructurePlacement placement, int x, int z) {
    }

    private VillageNeighbours() {
    }

    /** The structure set {@code structure} is placed by, if it is one spread at random (the villages'). */
    public static Optional<Placement> of(RegistryAccess registries, Structure structure) {
        return registries.lookupOrThrow(Registries.STRUCTURE_SET).listElements()
                .map(Holder::value)
                .filter(set -> set.placement() instanceof RandomSpreadStructurePlacement)
                .filter(set -> set.structures().stream().anyMatch(entry -> entry.structure().value() == structure))
                .findFirst()
                .map(Placement::new);
    }

    /** A structure set spread at random: its placement and the structures it may start. */
    public record Placement(StructureSet set) {

        RandomSpreadStructurePlacement spread() {
            return (RandomSpreadStructurePlacement) set.placement();
        }

        /** Whether a start of this set may stand in {@code biome}: one of its structures takes it. */
        boolean takes(Holder<Biome> biome) {
            return set.structures().stream().anyMatch(entry -> entry.structure().value().biomes().contains(biome));
        }
    }

    /**
     * The villages the world of {@code seed} would start within {@code reach} blocks of the chunk
     * {@code here} (itself among them when it is one), where their biome takes them.
     */
    public static List<Isolation.Spot> round(Placement placement, long seed, ChunkPos here, int reach, ChunkGenerator generator,
                                             RandomState random) {
        var spread = placement.spread();
        int spacing = spread.spacing();
        int reachChunks = Math.ceilDiv(reach, 16) + spacing;
        int fromX = Math.floorDiv(here.x - reachChunks, spacing);
        int toX = Math.floorDiv(here.x + reachChunks, spacing);
        int fromZ = Math.floorDiv(here.z - reachChunks, spacing);
        int toZ = Math.floorDiv(here.z + reachChunks, spacing);
        Predicate<Holder<Biome>> takes = placement::takes;
        var found = new ArrayList<Isolation.Spot>();
        for (int x = fromX; x <= toX; x++) {
            for (int z = fromZ; z <= toZ; z++) {
                start(spread, takes, seed, x, z, generator, random).ifPresent(found::add);
            }
        }
        return found;
    }

    /** The middle of a chunk, as a spot on the map. */
    public static Isolation.Spot middle(ChunkPos chunk) {
        return new Isolation.Spot(chunk.getMiddleBlockX(), chunk.getMiddleBlockZ());
    }

    private static Optional<Isolation.Spot> start(RandomSpreadStructurePlacement spread, Predicate<Holder<Biome>> takes, long seed,
                                                  int cellX, int cellZ, ChunkGenerator generator, RandomState random) {
        var cell = new Cell(seed, spread, cellX, cellZ);
        var known = CELLS.get(cell);
        if (known != null) {
            return known;
        }
        var chunk = spread.getPotentialStructureChunk(seed, cellX * spread.spacing(), cellZ * spread.spacing());
        Optional<Isolation.Spot> start = Optional.empty();
        if (spread.applyAdditionalChunkRestrictions(chunk.x, chunk.z, seed)) {
            var biome = generator.getBiomeSource().getNoiseBiome(QuartPos.fromBlock(chunk.getMiddleBlockX()),
                    QuartPos.fromBlock(generator.getSeaLevel()), QuartPos.fromBlock(chunk.getMiddleBlockZ()), random.sampler());
            if (takes.test(biome)) {
                start = Optional.of(middle(chunk));
            }
        }
        CELLS.put(cell, start);
        return start;
    }
}
