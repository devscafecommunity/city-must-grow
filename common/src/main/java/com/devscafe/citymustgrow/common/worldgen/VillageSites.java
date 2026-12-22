package com.devscafe.citymustgrow.common.worldgen;

import com.devscafe.citymustgrow.core.planning.Terrain;
import com.devscafe.citymustgrow.core.village.IsolationLevels;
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
 * chose or not at all). No chunk and no column is made; the survey has two stages, by what each
 * reading of the land costs (measured, {@code debug isolation calibrate}: a real column 11 ms, the
 * density's probe some tenths of a ms, the router's sketch some hundredths):
 * <ol>
 *   <li>the <b>sketch</b> ({@link NoiseTerrain#sketch}) on a coarse grid round the start only
 *       <em>ranks</em> the places of that grid by the land round them ({@link SiteSurvey#ranked}); it
 *       is off by several blocks, so it reads the sea with some slack and refuses nothing by itself;</li>
 *   <li>the best places are <b>confirmed</b> one after the other with the <b>probe</b>
 *       ({@link NoiseTerrain#probe}, the land within a block or two) on a hall's footprint
 *       ({@link Seat}), in a biome that takes a village; the first that seats a hall is the site.</li>
 * </ol>
 * A start whose own biome takes no village has none, as in the game (and costs one biome read); one
 * whose best places all fail has none either, and says why. How much the land round a site holds
 * ({@link #land}) is read only when a level is asked, on rings of probes.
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
    /** How far under the sea the sketch may put a place and still have it looked at: it reads land some blocks low. */
    static final int SLACK = 6;
    /** The most places confirmed for one start. */
    static final int MOST_TRIES = 8;
    /** Points read on each ring round a site to tell how much its land holds. */
    static final int RING_POINTS = 8;
    /** Points of a hall's footprint read to seat it. */
    static final int SEAT_POINTS = 9;
    /** Starts kept. */
    static final int KEPT = 16_384;

    private static final Map<Key, Survey> SURVEYS = Collections.synchronizedMap(kept());
    private static final Map<Key, Land> LANDS = Collections.synchronizedMap(kept());

    private static <V> Map<Key, V> kept() {
        return new LinkedHashMap<Key, V>(256, 0.75F, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<Key, V> eldest) {
                return size() > KEPT;
            }
        };
    }

    /** One start of one world, for the villages of one set ({@code set}: the same object for the server's run). */
    private record Key(long seed, Object set, ChunkGenerator generator, int x, int z) {
    }

    private VillageSites() {
    }

    /**
     * Where a village stands.
     *
     * @param x     the middle of its hall
     * @param floor the y of the hall's floor
     * @param z     the middle of its hall
     * @param tries places confirmed before this one seated a hall, itself among them
     */
    public record Site(int x, int floor, int z, int tries) {
    }

    /**
     * What the land round a site holds.
     *
     * @param mostLevel the highest level a village reaches on it
     * @param percent   the good land within a capital's reach, in hundredths
     */
    public record Land(int mostLevel, int percent) {
    }

    /**
     * What the seed says of one start.
     *
     * @param site    where its village stands, if it has one
     * @param biome   whether the biome of the start takes a village (where the game itself would start one)
     * @param refusal why the start has no village ({@code NONE}: it has one)
     * @param columns points of the land read for it (sketches and probes)
     */
    public record Survey(Optional<Site> site, boolean biome, SiteSurvey.Refusal refusal, int columns) {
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

    /**
     * What the land round the site of the start in {@code chunk} holds: read on rings of probes at
     * the radii a village of each level takes (decision formula-das-vilas, 6.2), once, when a level is
     * asked. A start with no site holds nothing more than a hamlet.
     */
    public static Land land(Object set, long seed, ChunkPos chunk, ChunkGenerator generator, RandomState random,
                            LevelHeightAccessor height, Predicate<Holder<Biome>> takes) {
        var key = new Key(seed, set, generator, chunk.x, chunk.z);
        var known = LANDS.get(key);
        if (known != null) {
            return known;
        }
        var land = of(set, seed, chunk, generator, random, height, takes).site()
                .map(site -> land(site, generator, random, height))
                .orElse(new Land(1, 0));
        LANDS.put(key, land);
        return land;
    }

    /** Forgets every survey (a world closed, or a measure of the cold cost). */
    public static void forget() {
        SURVEYS.clear();
        LANDS.clear();
    }

    /**
     * The land a survey reads: the cheap sketch of a column's top, the probe of a column, whether a
     * village's biome lies at a place, and the sea. The generator's in the game; any land in a test.
     */
    interface Reader {

        int sketch(int x, int z);

        Terrain.Column probe(int x, int z);

        boolean takes(int x, int y, int z);

        int seaLevel();
    }

    private static Survey survey(ChunkPos chunk, ChunkGenerator generator, RandomState random, LevelHeightAccessor height,
                                 Predicate<Holder<Biome>> takes) {
        return survey(chunk.getMiddleBlockX(), chunk.getMiddleBlockZ(), new Reader() {
            @Override
            public int sketch(int x, int z) {
                return NoiseTerrain.sketch(generator, random, height, x, z).groundY();
            }

            @Override
            public Terrain.Column probe(int x, int z) {
                return NoiseTerrain.probe(generator, random, height, x, z);
            }

            @Override
            public boolean takes(int x, int y, int z) {
                return takes.test(biome(generator, random, x, y, z));
            }

            @Override
            public int seaLevel() {
                return generator.getSeaLevel();
            }
        });
    }

    /** The survey of the start whose chunk's middle is ({@code midX}, {@code midZ}), on the land {@code land} reads. */
    static Survey survey(int midX, int midZ, Reader land) {
        int sea = land.seaLevel();
        if (!land.takes(midX, sea, midZ)) {
            return new Survey(Optional.empty(), false, SiteSurvey.Refusal.BIOME, 0);
        }
        var field = field(land, midX, midZ);
        int columns = field.size() * field.size();
        var ranked = SiteSurvey.ranked(field, MOST_OFFSET);
        var why = ranked.isEmpty() ? SiteSurvey.refusal(field, 0, 0) : SiteSurvey.Refusal.NONE;
        int tries = 0;
        for (var candidate : ranked) {
            if (tries == MOST_TRIES) {
                break;
            }
            tries++;
            int x = midX + candidate.dx();
            int z = midZ + candidate.dz();
            var seat = seat(land, x, z);
            columns += SEAT_POINTS;
            var refusal = seat.refusal();
            if (refusal == SiteSurvey.Refusal.NONE && !land.takes(x, seat.floor(), z)) {
                refusal = SiteSurvey.Refusal.BIOME;
            }
            if (refusal == SiteSurvey.Refusal.NONE) {
                return new Survey(Optional.of(new Site(x, seat.floor(), z, tries)), true, SiteSurvey.Refusal.NONE, columns);
            }
            // The reason kept is the best place's: what the start would need to have had a village.
            why = why == SiteSurvey.Refusal.NONE ? refusal : why;
        }
        return new Survey(Optional.empty(), true, why == SiteSurvey.Refusal.NONE ? SiteSurvey.Refusal.NO_LAND : why, columns);
    }

    /**
     * The land round ({@code midX}, {@code midZ}) as the noise sketches it, for ranking: the sea is
     * read {@link #SLACK} blocks low, so land the sketch puts a little under it is still looked at.
     */
    static SiteSurvey.Field field(Reader land, int midX, int midZ) {
        int sea = land.seaLevel();
        int size = 2 * HALF + 1;
        var tops = new int[size * size];
        var wet = new boolean[size * size];
        for (int row = 0; row < size; row++) {
            for (int column = 0; column < size; column++) {
                int top = land.sketch(midX + (column - HALF) * STEP, midZ + (row - HALF) * STEP);
                tops[column + row * size] = top;
                wet[column + row * size] = top < sea - SLACK;
            }
        }
        return new SiteSurvey.Field(STEP, size, tops, wet, sea - SLACK);
    }

    /** A hall's seat, or why it has none. */
    public record Seated(int floor, SiteSurvey.Refusal refusal) {
    }

    /** A hall seated with its middle at ({@code x}, {@code z}) of {@code generator}'s land, as the survey confirms a place. */
    public static Seated seat(ChunkGenerator generator, RandomState random, LevelHeightAccessor height, int x, int z, int sea) {
        return seat(new Reader() {
            @Override
            public int sketch(int sx, int sz) {
                return NoiseTerrain.sketch(generator, random, height, sx, sz).groundY();
            }

            @Override
            public Terrain.Column probe(int px, int pz) {
                return NoiseTerrain.probe(generator, random, height, px, pz);
            }

            @Override
            public boolean takes(int tx, int ty, int tz) {
                return true;
            }

            @Override
            public int seaLevel() {
                return sea;
            }
        }, x, z);
    }

    /** A hall seated with its middle at ({@code x}, {@code z}): the probe at its corners, the middles of its sides and its middle. */
    static Seated seat(Reader land, int x, int z) {
        var tops = new int[SEAT_POINTS];
        boolean wet = false;
        int i = 0;
        for (int dx = -FOOT; dx <= FOOT; dx += FOOT) {
            for (int dz = -FOOT; dz <= FOOT; dz += FOOT) {
                var column = land.probe(x + dx, z + dz);
                wet |= column.surface() != Terrain.Surface.BUILDABLE;
                tops[i++] = column.groundY();
            }
        }
        var refusal = Seat.why(tops, wet, land.seaLevel());
        return new Seated(refusal == SiteSurvey.Refusal.NONE ? Seat.of(tops, wet, land.seaLevel()).orElseThrow() : 0, refusal);
    }

    /** What the land round {@code site} holds, on rings of probes at the levels' radii. */
    static Land land(Site site, ChunkGenerator generator, RandomState random, LevelHeightAccessor height) {
        var radii = IsolationLevels.radii();
        var tops = new int[radii.size()][RING_POINTS];
        var wet = new boolean[radii.size()][RING_POINTS];
        for (int ring = 0; ring < radii.size(); ring++) {
            for (int point = 0; point < RING_POINTS; point++) {
                // Each ring is turned half a step from the one before, so the rings do not line up on eight spokes.
                double angle = 2 * Math.PI * (point + (ring % 2) * 0.5) / RING_POINTS;
                var column = NoiseTerrain.probe(generator, random, height, site.x() + (int) Math.round(radii.get(ring) * Math.cos(angle)),
                        site.z() + (int) Math.round(radii.get(ring) * Math.sin(angle)));
                tops[ring][point] = column.groundY();
                wet[ring][point] = column.surface() != Terrain.Surface.BUILDABLE;
            }
        }
        var rings = new SiteSurvey.Rings(site.floor(), tops, wet, generator.getSeaLevel());
        return new Land(SiteSurvey.mostLevel(rings), SiteSurvey.landPercent(rings));
    }

    private static Holder<Biome> biome(ChunkGenerator generator, RandomState random, int x, int y, int z) {
        return generator.getBiomeSource().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y + 1), QuartPos.fromBlock(z),
                random.sampler());
    }
}
