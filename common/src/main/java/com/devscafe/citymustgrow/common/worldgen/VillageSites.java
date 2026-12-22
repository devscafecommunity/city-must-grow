package com.devscafe.citymustgrow.common.worldgen;

import com.devscafe.citymustgrow.core.village.SiteSurvey;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;

/**
 * The site of the village a chunk starts, planned from the seed (playtest 2026-12-22: villages the
 * seed promised were not there, because the hall was seated in the middle of the chunk the game
 * chose or not at all). The generator's noise router is read on a coarse grid round the start
 * ({@link NoiseTerrain#sketch}, {@link SiteSurvey.Field}: no chunk and no column is made), the
 * places of that grid are ranked by the land round them, and the best one whose footprint seats a
 * hall ({@link Seat}) in a biome that takes a village is the site. A start with no such place within {@link #MOST_OFFSET}
 * blocks has no village, and says why.
 *
 * <p>A function of the seed, the chunk and the biomes taken; kept per start ({@link #KEPT}, the most
 * recent), so the game asking where a village is, its neighbours asking how remote it stands and
 * the chunk making it all read one survey. Safe from any thread: two threads surveying the same
 * start reach the same answer.
 */
public final class VillageSites {

    /** Blocks between two samples of the land. */
    public static final int STEP = 16;
    /** Samples from the start to the edge of the land read: {@link #MOST_OFFSET} + {@link SiteSurvey#LAND_REACH}. */
    static final int HALF = 6;
    /**
     * The farthest a site lies from the middle of its start chunk, on each axis. A grown village
     * reaches {@link GrownVillage#REACH} blocks round its hall, and the game only finds a structure's
     * pieces within 8 chunks of its start: 32 + 96 stays inside.
     */
    public static final int MOST_OFFSET = 32;
    /** Half the side of the footprint a hall is seated on (the largest hall is 15 x 13). */
    static final int FOOT = 7;
    /** Starts kept. */
    static final int KEPT = 16_384;

    private static final Map<Key, Survey> SURVEYS = Collections.synchronizedMap(
            new LinkedHashMap<Key, Survey>(256, 0.75F, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<Key, Survey> eldest) {
                    return size() > KEPT;
                }
            });

    /** One start of one world, for the villages of one set ({@code set}: the same object for the server's run). */
    private record Key(long seed, Object set, ChunkGenerator generator, int x, int z) {
    }

    private VillageSites() {
    }

    /**
     * Where a village stands.
     *
     * @param x         the middle of its hall
     * @param floor     the y of the hall's floor
     * @param z         the middle of its hall
     * @param mostLevel the highest level the land round it holds
     * @param land      the good land round it, in hundredths
     */
    public record Site(int x, int floor, int z, int mostLevel, int land) {
    }

    /**
     * What the seed says of one start.
     *
     * @param site    where its village stands, if it has one
     * @param middle  why the middle of the chunk, where the hall used to be seated, is no place ({@code NONE}: it is one)
     * @param refusal why the start has no village ({@code NONE}: it has one)
     * @param samples columns of the generator read for it
     */
    public record Survey(Optional<Site> site, SiteSurvey.Refusal middle, SiteSurvey.Refusal refusal, int samples) {
    }

    /**
     * The survey of the start in {@code chunk}, for villages standing in the biomes {@code takes}
     * accepts; {@code set} tells one set of villages from another in what is kept.
     */
    public static Survey of(Object set, long seed, ChunkPos chunk, ChunkGenerator generator, RandomState random,
                            LevelHeightAccessor height, Predicate<Holder<Biome>> takes) {
        var key = new Key(seed, set, generator, chunk.x, chunk.z);
        var known = SURVEYS.get(key);
        if (known != null) {
            return known;
        }
        var survey = survey(chunk, generator, random, height, takes);
        SURVEYS.put(key, survey);
        return survey;
    }

    /** Forgets every survey (a world closed, or a test measuring the cold cost). */
    public static void forget() {
        SURVEYS.clear();
    }

    private static Survey survey(ChunkPos chunk, ChunkGenerator generator, RandomState random, LevelHeightAccessor height,
                                 Predicate<Holder<Biome>> takes) {
        int midX = chunk.getMiddleBlockX();
        int midZ = chunk.getMiddleBlockZ();
        int sea = generator.getSeaLevel();
        var read = new int[] {0};
        var middle = seat(generator, random, height, midX, midZ, sea, read);
        var middleRefusal = middle.refusal();
        if (middleRefusal == SiteSurvey.Refusal.NONE && !takes.test(biome(generator, random, midX, middle.floor(), midZ))) {
            middleRefusal = SiteSurvey.Refusal.BIOME;
        }
        var field = field(generator, random, height, midX, midZ, sea);
        read[0] += field.size() * field.size();
        var worst = middleRefusal;
        for (var candidate : SiteSurvey.ranked(field, MOST_OFFSET)) {
            int x = midX + candidate.dx();
            int z = midZ + candidate.dz();
            var seat = seat(generator, random, height, x, z, sea, read);
            if (seat.refusal() != SiteSurvey.Refusal.NONE) {
                continue;
            }
            if (!takes.test(biome(generator, random, x, seat.floor(), z))) {
                worst = worst == SiteSurvey.Refusal.NONE ? SiteSurvey.Refusal.BIOME : worst;
                continue;
            }
            return new Survey(Optional.of(new Site(x, seat.floor(), z, candidate.mostLevel(), candidate.landPercent())),
                    middleRefusal, SiteSurvey.Refusal.NONE, read[0]);
        }
        if (worst == SiteSurvey.Refusal.NONE) {
            // The middle seats a hall in a biome that takes it, yet no place had land round it.
            worst = SiteSurvey.Refusal.NO_LAND;
        }
        return new Survey(Optional.empty(), middleRefusal, worst, read[0]);
    }

    /** The land round ({@code midX}, {@code midZ}) as the generator shapes it. */
    static SiteSurvey.Field field(ChunkGenerator generator, RandomState random, LevelHeightAccessor height, int midX, int midZ,
                                  int sea) {
        int size = 2 * HALF + 1;
        var tops = new int[size * size];
        var wet = new boolean[size * size];
        for (int row = 0; row < size; row++) {
            for (int column = 0; column < size; column++) {
                var read = NoiseTerrain.sketch(generator, random, height, midX + (column - HALF) * STEP, midZ + (row - HALF) * STEP);
                tops[column + row * size] = read.groundY();
                wet[column + row * size] = read.surface() != com.devscafe.citymustgrow.core.planning.Terrain.Surface.BUILDABLE;
            }
        }
        return new SiteSurvey.Field(STEP, size, tops, wet, sea);
    }

    /** A hall's seat, or why it has none. */
    record Seated(int floor, SiteSurvey.Refusal refusal) {
    }

    /** A hall seated with its middle at ({@code x}, {@code z}): its corners, the middles of its sides and its middle. */
    private static Seated seat(ChunkGenerator generator, RandomState random, LevelHeightAccessor height, int x, int z, int sea,
                               int[] read) {
        var tops = new int[9];
        boolean wet = false;
        int i = 0;
        for (int dx = -FOOT; dx <= FOOT; dx += FOOT) {
            for (int dz = -FOOT; dz <= FOOT; dz += FOOT) {
                var column = NoiseTerrain.sketch(generator, random, height, x + dx, z + dz);
                wet |= column.surface() != com.devscafe.citymustgrow.core.planning.Terrain.Surface.BUILDABLE;
                tops[i++] = column.groundY();
            }
        }
        read[0] += tops.length;
        var refusal = Seat.why(tops, wet, sea);
        return new Seated(refusal == SiteSurvey.Refusal.NONE ? Seat.of(tops, wet, sea).orElseThrow() : 0, refusal);
    }

    private static Holder<Biome> biome(ChunkGenerator generator, RandomState random, int x, int y, int z) {
        return generator.getBiomeSource().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y + 1), QuartPos.fromBlock(z),
                random.sampler());
    }
}
