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
 * recipe the village would raise it from ({@link FoundingHall}), with a bed for each of the people
 * it starts with and the bell the village is found by. The rest it grows in play.
 *
 * <p>Everything here is a function of the world's seed, the chunk and the landscape: the hall,
 * its turn and its place. Nothing touches the living world, so the game may plan it on any thread.
 */
public final class VillageStructure extends Structure {

    private static final Codec<Landscape> LANDSCAPE = Codec.STRING.xmap(
            name -> Landscape.valueOf(name.toUpperCase(Locale.ROOT)), landscape -> landscape.name().toLowerCase(Locale.ROOT));

    public static final MapCodec<VillageStructure> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            settingsCodec(instance),
            LANDSCAPE.fieldOf("landscape").forGetter(VillageStructure::landscape)
    ).apply(instance, VillageStructure::new));

    /** Salt of the chunk's draw, so the hall does not follow any other draw of the chunk. */
    private static final long SALT = 0x43_4D_47_48_41_4C_4CL;

    private final Landscape landscape;

    public VillageStructure(StructureSettings settings, Landscape landscape) {
        super(settings);
        this.landscape = landscape;
    }

    public Landscape landscape() {
        return landscape;
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        return plan(context.seed(), context.chunkPos(), context.chunkGenerator(), context.randomState(), context.heightAccessor())
                .map(piece -> new GenerationStub(piece.getBoundingBox().getCenter().atY(piece.getBoundingBox().minY() + 1),
                        pieces -> pieces.addPiece(piece)));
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
                blueprint.height(), depth));
    }

    /**
     * The y of the ground the hall stands on: the mean of its corners and middle, as the game seats
     * its own structures (the terrain is then fitted round it). Empty over water: a village is not
     * founded in a lake.
     */
    private static OptionalInt ground(ChunkGenerator generator, RandomState randomState, LevelHeightAccessor height,
                                      int x, int z, int width, int depth) {
        int sum = 0;
        int[][] samples = {{x, z}, {x + width - 1, z}, {x, z + depth - 1}, {x + width - 1, z + depth - 1},
            {x + width / 2, z + depth / 2}};
        for (var sample : samples) {
            int surface = generator.getFirstOccupiedHeight(sample[0], sample[1], Heightmap.Types.WORLD_SURFACE_WG, height,
                    randomState);
            var column = generator.getBaseColumn(sample[0], sample[1], height, randomState);
            if (!column.getBlock(surface - 1).getFluidState().isEmpty()) {
                return OptionalInt.empty();
            }
            sum += surface - 1;
        }
        return OptionalInt.of(Math.round(sum / (float) samples.length));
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
