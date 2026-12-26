package com.devscafe.citymustgrow.common.worldgen;

import com.devscafe.citymustgrow.core.village.Isolation;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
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
 * site the seed gives each start ({@link VillageSites}: the land and the biome, read from the
 * generator's noise). No chunk is generated or loaded, so the look reaches far past any render
 * distance, and every thread and every player sees the same neighbours. A start with no site (open
 * sea, cliffs, a biome that takes no village) is no neighbour: only villages that will really be
 * there count (playtest 2026-12-22).
 *
 * <p>Each start's survey is a function of the seed and the chunk, kept by {@link VillageSites}: a
 * region's villages are worked out once, whichever of them is generated first.
 */
public final class VillageNeighbours {

    /** How far round a village its neighbours are looked for, in blocks, unless the data pack says otherwise. */
    public static final int REACH = 1_536;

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

    /** One cell of the villages' placement: the chunk the game starts it in, and what the seed says of the site. */
    public record Cell(ChunkPos start, VillageSites.Survey survey) {

        /** Where its village stands, if it has one. */
        public Optional<Isolation.Spot> spot() {
            return survey.site().map(site -> new Isolation.Spot(site.x(), site.z()));
        }
    }

    /**
     * The villages the world of {@code seed} really has within {@code reach} blocks of the chunk
     * {@code here} (the one it starts among them, when it has one), each where its site was surveyed
     * ({@link VillageSites}): a start with no land for a village is no neighbour.
     */
    public static List<Isolation.Spot> round(Placement placement, long seed, ChunkPos here, int reach, ChunkGenerator generator,
                                             RandomState random, LevelHeightAccessor height) {
        var found = new ArrayList<Isolation.Spot>();
        for (var cell : cells(placement, seed, here, reach, generator, random, height)) {
            cell.spot().ifPresent(found::add);
        }
        return found;
    }

    /** Every start the game's placement gives within {@code reach} blocks of {@code here}, with or without a village. */
    public static List<Cell> cells(Placement placement, long seed, ChunkPos here, int reach, ChunkGenerator generator,
                                   RandomState random, LevelHeightAccessor height) {
        var spread = placement.spread();
        int spacing = spread.spacing();
        int reachChunks = Math.ceilDiv(reach, 16) + spacing;
        int fromX = Math.floorDiv(here.x - reachChunks, spacing);
        int toX = Math.floorDiv(here.x + reachChunks, spacing);
        int fromZ = Math.floorDiv(here.z - reachChunks, spacing);
        int toZ = Math.floorDiv(here.z + reachChunks, spacing);
        var found = new ArrayList<Cell>();
        for (int x = fromX; x <= toX; x++) {
            for (int z = fromZ; z <= toZ; z++) {
                var chunk = spread.getPotentialStructureChunk(seed, x * spacing, z * spacing);
                if (spread.applyAdditionalChunkRestrictions(chunk.x, chunk.z, seed)) {
                    found.add(new Cell(chunk, site(placement, seed, chunk, generator, random, height)));
                }
            }
        }
        return found;
    }

    /** What the seed says of the village starting in {@code chunk}. */
    public static VillageSites.Survey site(Placement placement, long seed, ChunkPos chunk, ChunkGenerator generator,
                                           RandomState random, LevelHeightAccessor height) {
        return VillageSites.of(placement.spread(), seed, chunk, generator, random, height, placement::takes);
    }

    /** What the land round the village starting in {@code chunk} holds ({@link VillageSites#land}). */
    public static VillageSites.Land land(Placement placement, long seed, ChunkPos chunk, ChunkGenerator generator,
                                         RandomState random, LevelHeightAccessor height) {
        return VillageSites.land(placement.spread(), seed, chunk, generator, random, height, placement::takes);
    }

    /**
     * The heights {@code generator} shapes its land within. Only a fallback for when no live world's
     * own accessor is at hand: a flat world's generator answers its own {@code getMinY} as 0, never
     * the dimension's real one (often -64), so a survey read on this is off by however far the two
     * differ — pass the real {@link LevelHeightAccessor} of the world instead wherever one exists.
     */
    public static LevelHeightAccessor heights(ChunkGenerator generator) {
        return LevelHeightAccessor.create(generator.getMinY(), generator.getGenDepth());
    }

    /** The middle of a chunk, as a spot on the map. */
    public static Isolation.Spot middle(ChunkPos chunk) {
        return new Isolation.Spot(chunk.getMiddleBlockX(), chunk.getMiddleBlockZ());
    }
}
