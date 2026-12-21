package com.devscafe.citymustgrow.common.worldgen;

import com.devscafe.citymustgrow.core.building.Orientation;
import com.devscafe.citymustgrow.core.building.Placement;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.structure.FoundingHall;
import com.devscafe.citymustgrow.core.structure.Structures;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

/**
 * A village the world generates, in the place and the biomes the game gives its own villages: it
 * starts as our level-1 town hall in the middle of the chunk the game chose, built from the same
 * recipe the village would raise it from ({@link FoundingHall}), its first people ({@code founders},
 * more than the hall has beds) and the bell the village is found by. The rest it grows in play.
 *
 * <p>Everything here is a function of the world's seed, the chunk and the landscape: the hall,
 * its turn and its place. Nothing touches the living world, so the game may plan it on any thread.
 */
public final class VillageStructure extends Structure {

    private static final Codec<Landscape> LANDSCAPE = Codec.STRING.xmap(
            name -> Landscape.valueOf(name.toUpperCase(Locale.ROOT)), landscape -> landscape.name().toLowerCase(Locale.ROOT));

    /** The most people a data pack may have a village born with. */
    static final int MOST_FOUNDERS = 64;
    /** The highest level a data pack may have its villages grown to. */
    static final int MOST_LEVEL = 6;

    public static final MapCodec<VillageStructure> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            settingsCodec(instance),
            LANDSCAPE.fieldOf("landscape").forGetter(VillageStructure::landscape),
            Codec.intRange(1, MOST_FOUNDERS).optionalFieldOf("founders", FoundingHall.FOUNDERS)
                    .forGetter(VillageStructure::founders),
            Codec.intRange(1, MOST_LEVEL).optionalFieldOf("grown_to_level", 1).forGetter(VillageStructure::grownToLevel)
    ).apply(instance, VillageStructure::new));

    /** Salt of the chunk's draw, so the hall does not follow any other draw of the chunk. */
    private static final long SALT = 0x43_4D_47_48_41_4C_4CL;

    private final Landscape landscape;
    private final int founders;
    private final int grownToLevel;

    public VillageStructure(StructureSettings settings, Landscape landscape, int founders) {
        this(settings, landscape, founders, 1);
    }

    public VillageStructure(StructureSettings settings, Landscape landscape, int founders, int grownToLevel) {
        super(settings);
        this.landscape = landscape;
        this.founders = founders;
        this.grownToLevel = grownToLevel;
    }

    /**
     * The level the village has grown to by the time it is found (docs/decisions/formula-das-vilas.md,
     * step 3): 1, its founding hall alone; above, what its growth raised to reach that level
     * ({@link GrownVillage}).
     */
    public int grownToLevel() {
        return grownToLevel;
    }

    public Landscape landscape() {
        return landscape;
    }

    /** The people the village is born with ({@link FoundingHall#FOUNDERS} unless the data pack says otherwise). */
    public int founders() {
        return founders;
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        // Where the village stands is cheap to tell (the game asks it of hundreds of chunks for a map or
        // /locate); what it grew into is worked out only when the chunk really makes it.
        return plan(context.seed(), context.chunkPos(), context.chunkGenerator(), context.randomState(), context.heightAccessor())
                .map(piece -> new GenerationStub(piece.getBoundingBox().getCenter().atY(piece.getBoundingBox().minY() + 1),
                        pieces -> {
                            pieces.addPiece(piece);
                            GrownVillage.pieces(piece, landscape, grownToLevel, context.seed(), context.chunkGenerator(),
                                    context.randomState(), context.heightAccessor()).forEach(pieces::addPiece);
                        }));
    }

    /**
     * The hall this village would stand as in {@code chunk} of the world of {@code seed}: drawn from
     * the seed and the chunk, turned, centred on the chunk (it fits inside it) and seated on the
     * ground the generator gives there. The same at worldgen and later, so a village found at a bell
     * can tell the hall it was born with. Empty over water, or if no hall can be made.
     */
    public Optional<FoundingHallPiece> plan(long seed, ChunkPos chunk, ChunkGenerator generator, RandomState randomState,
                                            LevelHeightAccessor height) {
        var draw = SimRandom.seeded(seed).fork(SALT).fork(chunk.toLong());
        var recipe = FoundingHall.recipe(landscape, draw.nextLong());
        var emission = recipe.flatMap(Structures::emit);
        if (emission.isEmpty()) {
            return Optional.empty();
        }
        var blueprint = emission.get().blueprint();
        int rotation = draw.nextInt(4);
        boolean turned = rotation % 2 == 1;
        int width = turned ? blueprint.depth() : blueprint.width();
        int depth = turned ? blueprint.width() : blueprint.depth();
        int x = chunk.getMiddleBlockX() - width / 2;
        int z = chunk.getMiddleBlockZ() - depth / 2;
        var ground = ground(generator, randomState, height, x, z, width, depth);
        if (ground.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new FoundingHallPiece(recipe.get().id(), new BlockPos(x, ground.getAsInt(), z), rotation, width,
                blueprint.height(), depth, founders));
    }

    /**
     * The y of the ground the hall stands on ({@link Seat}), read at its corners, the middles of
     * its sides and its middle; empty where a village cannot stand.
     */
    private static OptionalInt ground(ChunkGenerator generator, RandomState randomState, LevelHeightAccessor height,
                                      int x, int z, int width, int depth) {
        int[] xs = {x, x + width / 2, x + width - 1};
        int[] zs = {z, z + depth / 2, z + depth - 1};
        var tops = new int[xs.length * zs.length];
        boolean wet = false;
        int i = 0;
        for (int sx : xs) {
            for (int sz : zs) {
                // The highest block of the column, the land's top: the hall's floor takes its place
                // (playtest 2026-12-19: read one lower, halls and their fields were sunk a block).
                int top = generator.getFirstOccupiedHeight(sx, sz, Heightmap.Types.WORLD_SURFACE_WG, height, randomState);
                var column = generator.getBaseColumn(sx, sz, height, randomState);
                wet |= !column.getBlock(top).getFluidState().isEmpty();
                tops[i++] = top;
            }
        }
        return Seat.of(tops, wet, generator.getSeaLevel());
    }

    @Override
    public StructureType<?> type() {
        return GeneratedVillages.type();
    }

    /** Where a cell of the hall's blueprint lands in the world, for its piece. */
    static BlockPos at(FoundingHallPiece piece, int x, int y, int z) {
        var placed = Orientation.place(piece.lot(), piece.blueprint(), piece.rotation(), new Placement(x, y, z,
                Placement.NO_STATE, Placement.Kind.SOLID));
        return new BlockPos(placed.x(), placed.y(), placed.z());
    }
}
