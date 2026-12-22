package com.devscafe.citymustgrow.common.worldgen;

import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.core.building.Orientation;
import com.devscafe.citymustgrow.core.building.Placement;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.structure.FoundingHall;
import com.devscafe.citymustgrow.core.structure.Structures;
import com.devscafe.citymustgrow.core.village.Isolation;
import com.devscafe.citymustgrow.core.village.IsolationLevels;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkGenerator;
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
            Codec.intRange(1, MOST_LEVEL).optionalFieldOf("grown_to_level", 1).forGetter(VillageStructure::grownToLevel),
            ByIsolation.CODEC.optionalFieldOf("level_by_isolation", ByIsolation.OFF).forGetter(VillageStructure::byIsolation)
    ).apply(instance, VillageStructure::new));

    /**
     * The level the village is born at by how remote it stands (playtest 2026-12-20): with
     * {@code enabled}, the neighbours the seed puts within {@code reach} blocks decide it
     * ({@link IsolationLevels}), never above {@code most_level} (what a server lets its generation
     * afford: a capital is grown in some 15 s of a generation thread); off, every village grows to
     * {@code grown_to_level}, as before.
     */
    public record ByIsolation(boolean enabled, int reach, int mostLevel) {

        static final ByIsolation OFF = new ByIsolation(false, VillageNeighbours.REACH, MOST_LEVEL);
        static final int LEAST_REACH = 256;
        static final int MOST_REACH = 4_096;

        static final Codec<ByIsolation> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.BOOL.optionalFieldOf("enabled", true).forGetter(ByIsolation::enabled),
                Codec.intRange(LEAST_REACH, MOST_REACH).optionalFieldOf("reach", VillageNeighbours.REACH).forGetter(ByIsolation::reach),
                Codec.intRange(1, MOST_LEVEL).optionalFieldOf("most_level", MOST_LEVEL).forGetter(ByIsolation::mostLevel)
        ).apply(instance, ByIsolation::new));
    }

    /** Salt of the chunk's draw, so the hall does not follow any other draw of the chunk. */
    private static final long SALT = 0x43_4D_47_48_41_4C_4CL;

    private static final long NANOS_PER_MILLI = 1_000_000L;

    /** Salt of the draw that nudges a village's level ({@link IsolationLevels#jitter}). */
    private static final long LEVEL_SALT = 0x43_4D_47_4C_45_56_4CL;

    private final Landscape landscape;
    private final int founders;
    private final int grownToLevel;
    private final ByIsolation byIsolation;
    /** The structure set this village is placed by, found once it is asked (the registries are not there at decoding). */
    private volatile Optional<VillageNeighbours.Placement> placement;

    public VillageStructure(StructureSettings settings, Landscape landscape, int founders) {
        this(settings, landscape, founders, 1);
    }

    public VillageStructure(StructureSettings settings, Landscape landscape, int founders, int grownToLevel) {
        this(settings, landscape, founders, grownToLevel, ByIsolation.OFF);
    }

    public VillageStructure(StructureSettings settings, Landscape landscape, int founders, int grownToLevel, ByIsolation byIsolation) {
        super(settings);
        this.landscape = landscape;
        this.founders = founders;
        this.grownToLevel = grownToLevel;
        this.byIsolation = byIsolation;
    }

    /** Whether, and how far round, the village's level is read from how remote it stands. */
    public ByIsolation byIsolation() {
        return byIsolation;
    }

    /**
     * How remote the village starting in {@code chunk} stands: its neighbours where the seed would
     * put them within the reach ({@link VillageNeighbours}). Empty if this village is placed by no
     * set spread at random (then its level is {@code grown_to_level}).
     */
    public Optional<Isolation> isolation(RegistryAccess registries, long seed, ChunkPos chunk, ChunkGenerator generator,
                                         RandomState random) {
        return placement(registries).map(set -> Isolation.of(
                VillageNeighbours.site(set, seed, chunk, generator, random, VillageNeighbours.heights(generator)).site()
                        .map(site -> new Isolation.Spot(site.x(), site.z())).orElseGet(() -> VillageNeighbours.middle(chunk)),
                VillageNeighbours.round(set, seed, chunk, byIsolation.reach(), generator, random), byIsolation.reach()));
    }

    /** The set this village is placed by, if it is one spread at random. */
    private Optional<VillageNeighbours.Placement> placement(RegistryAccess registries) {
        var found = placement;
        if (found == null) {
            found = VillageNeighbours.of(registries, this);
            placement = found;
        }
        return found;
    }

    /**
     * What the seed says of the village starting in {@code chunk}: where it stands, and how much its
     * land holds ({@link VillageSites}). The villages of one set share the survey, so whichever of
     * them the game tries there finds the same site.
     */
    public VillageSites.Survey site(RegistryAccess registries, long seed, ChunkPos chunk, ChunkGenerator generator,
                                    RandomState random, LevelHeightAccessor height) {
        return placement(registries)
                .map(set -> VillageNeighbours.site(set, seed, chunk, generator, random, height))
                .orElseGet(() -> VillageSites.of(this, seed, chunk, generator, random, height, biomes()::contains));
    }

    /**
     * The level the village starting in {@code chunk} has grown to by the time it is found: by how
     * remote it stands and the seed's nudge ({@link IsolationLevels}), or {@code grown_to_level} when
     * that is off.
     */
    public int levelAt(RegistryAccess registries, long seed, ChunkPos chunk, ChunkGenerator generator, RandomState random) {
        if (!byIsolation.enabled()) {
            return grownToLevel;
        }
        long draw = SimRandom.seeded(seed).fork(LEVEL_SALT).fork(chunk.toLong()).nextLong();
        // Never a level the land cannot hold (playtest 2026-12-22: a "level 3" of five pieces).
        int holds = site(registries, seed, chunk, generator, random, VillageNeighbours.heights(generator)).site()
                .map(VillageSites.Site::mostLevel).orElse(MOST_LEVEL);
        return isolation(registries, seed, chunk, generator, random)
                .map(isolation -> Math.min(holds, Math.min(byIsolation.mostLevel(), IsolationLevels.DEFAULT.level(isolation, draw))))
                .orElse(grownToLevel);
    }

    /**
     * The level the village has grown to by the time it is found (docs/decisions/formula-das-vilas.md,
     * step 3) when its level is not read from how remote it stands ({@link #levelAt}): 1, its founding
     * hall alone; above, what its growth raised to reach that level ({@link GrownVillage}).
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
        return plan(context.registryAccess(), context.seed(), context.chunkPos(), context.chunkGenerator(), context.randomState(),
                context.heightAccessor())
                .map(piece -> new GenerationStub(piece.getBoundingBox().getCenter().atY(piece.getBoundingBox().minY() + 1),
                        pieces -> {
                            pieces.addPiece(piece);
                            long began = System.nanoTime();
                            int level = levelAt(context.registryAccess(), context.seed(), context.chunkPos(),
                                    context.chunkGenerator(), context.randomState());
                            long rated = System.nanoTime();
                            var grown = GrownVillage.pieces(piece, landscape, level, context.seed(), context.chunkGenerator(),
                                    context.randomState(), context.heightAccessor(), context.structureTemplateManager());
                            grown.forEach(pieces::addPiece);
                            CityMustGrow.LOG.info("a village of level {} starts at chunk {}, its hall at {}: rated in {} ms, grown in {} ms, {} pieces",
                                    level, context.chunkPos(), piece.getBoundingBox().getCenter().toShortString(), (rated - began) / NANOS_PER_MILLI, (System.nanoTime() - rated) / NANOS_PER_MILLI,
                                    grown.size());
                        }));
    }

    /**
     * The hall this village would stand as in {@code chunk} of the world of {@code seed}: drawn from
     * the seed and the chunk, turned, centred on the site the seed's survey chose near the chunk ({@link VillageSites}) and seated on the
     * ground the generator gives there. The same at worldgen and later, so a village found at a bell
     * can tell the hall it was born with. Empty where the survey found no site, or if no hall can be made.
     */
    public Optional<FoundingHallPiece> plan(RegistryAccess registries, long seed, ChunkPos chunk, ChunkGenerator generator,
                                            RandomState randomState, LevelHeightAccessor height) {
        var site = site(registries, seed, chunk, generator, randomState, height).site();
        if (site.isEmpty()) {
            return Optional.empty();
        }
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
        int x = site.get().x() - width / 2;
        int z = site.get().z() - depth / 2;
        // The survey chose the place from the noise's sketch of the land; the floor is the land the
        // generator really makes there. A site is never given up here: what the seed promised stands.
        int ground = ground(generator, randomState, height, x, z, width, depth);
        return Optional.of(new FoundingHallPiece(recipe.get().id(), new BlockPos(x, ground, z), rotation, width,
                blueprint.height(), depth, founders));
    }

    /**
     * The y of the ground the hall stands on: the mean of the land's tops at its corners and its
     * middle, as the generator makes them, and never under the sea (the game floods what is dug there).
     */
    private static int ground(ChunkGenerator generator, RandomState randomState, LevelHeightAccessor height,
                              int x, int z, int width, int depth) {
        int[][] points = {{x, z}, {x + width - 1, z}, {x + width / 2, z + depth / 2}, {x, z + depth - 1}, {x + width - 1, z + depth - 1}};
        int sum = 0;
        for (int[] point : points) {
            sum += NoiseTerrain.read(generator, randomState, height, point[0], point[1]).groundY();
        }
        return Math.max(generator.getSeaLevel(), Math.round(sum / (float) points.length));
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
