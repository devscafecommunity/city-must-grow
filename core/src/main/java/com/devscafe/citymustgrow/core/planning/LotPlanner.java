package com.devscafe.citymustgrow.core.planning;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.planning.Terrain.Surface;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.VillagePlan;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.IntStream;

/**
 * Chooses where the next building goes. Candidate lots are tried ring by ring outwards from the
 * village center, so the village grows compactly around its plaza; within a ring the spot that
 * needs the least earth moved wins (then the closest, then x, z), so it also prefers flat land.
 *
 * <p>A lot is valid when it stays out of the plaza, keeps a path's width from every other lot,
 * covers only buildable ground (no water, lava, buildings, roads or trees) and its ground varies
 * by at most {@link Settings#maxHeightSpread()} blocks; it is levelled at the median height.
 * Pure and deterministic; every terrain column is read at most once per call.
 */
public final class LotPlanner {

    /** Distances in blocks. */
    public record Settings(int maxRadius, int plazaRadius, int pathMargin, int maxHeightSpread, int step) {

        public static Settings defaults() {
            return new Settings(48, 5, 2, 2, 2);
        }
    }

    private record Candidate(Lot lot, long cost, long distance) {
    }

    private static final Comparator<Candidate> PREFERENCE = Comparator.comparingLong(Candidate::cost)
            .thenComparingLong(Candidate::distance)
            .thenComparingInt(candidate -> candidate.lot().origin().x())
            .thenComparingInt(candidate -> candidate.lot().origin().z());

    private final Settings settings;
    /** Lot-center offsets within the village radius, ring by ring; they depend on the settings only. */
    private final List<int[][]> rings;

    public LotPlanner(Settings settings) {
        this.settings = settings;
        this.rings = offsetsByRing(settings);
    }

    public Optional<Lot> plan(ResourceId building, int width, int depth, Position center, VillagePlan plan, Terrain terrain) {
        var ground = new Ground(terrain, center, settings.maxRadius() + Math.max(width, depth));
        var existing = plan.lots();
        var heights = new int[width * depth];
        for (var ring : rings) {
            Candidate best = null;
            for (var offset : ring) {
                var candidate = candidate(building, width, depth, center, offset, existing, ground, heights);
                if (candidate != null && (best == null || PREFERENCE.compare(candidate, best) < 0)) {
                    best = candidate;
                }
            }
            if (best != null) {
                return Optional.of(best.lot());
            }
        }
        return Optional.empty();
    }

    /**
     * Whether a lot planned earlier (a plot set aside) still fits the ground as it is now (R2.1):
     * every column natural and dry, and flat enough. The world may have changed since: a player built
     * on it, a tree grew, the ground was dug. Never true over anything not natural.
     */
    public boolean stillFits(Lot lot, Terrain terrain) {
        int lowest = Integer.MAX_VALUE;
        int highest = Integer.MIN_VALUE;
        for (int dx = 0; dx < lot.width(); dx++) {
            for (int dz = 0; dz < lot.depth(); dz++) {
                var column = terrain.column(lot.origin().x() + dx, lot.origin().z() + dz);
                if (column.surface() != Surface.BUILDABLE) {
                    return false;
                }
                lowest = Math.min(lowest, column.groundY());
                highest = Math.max(highest, column.groundY());
            }
        }
        return highest - lowest <= settings.maxHeightSpread();
    }

    /** Lot-center offsets within the village radius, grouped in rings two steps wide. */
    private static List<int[][]> offsetsByRing(Settings settings) {
        int radius = settings.maxRadius();
        int ringWidth = 2 * settings.step();
        var offsets = IntStream.rangeClosed(-radius / settings.step(), radius / settings.step()).boxed()
                .flatMap(i -> IntStream.rangeClosed(-radius / settings.step(), radius / settings.step())
                        .mapToObj(j -> new int[] {i * settings.step(), j * settings.step()}))
                .filter(offset -> distanceSquared(offset) <= (long) radius * radius)
                .toList();
        var rings = new TreeMap<Integer, List<int[]>>();
        offsets.forEach(offset -> rings.computeIfAbsent((int) (Math.sqrt(distanceSquared(offset)) / ringWidth),
                ring -> new ArrayList<>()).add(offset));
        return rings.values().stream().map(ring -> ring.toArray(int[][]::new)).toList();
    }

    /** The lot centered at {@code offset}, levelled, or null if it cannot go there. */
    private Candidate candidate(ResourceId building, int width, int depth, Position center, int[] offset,
                                List<Lot> existing, Ground ground, int[] heights) {
        var origin = new Position(center.x() + offset[0] - width / 2, center.y(), center.z() + offset[1] - depth / 2);
        var footprint = new Lot(building, origin, width, depth);
        long plaza = (long) settings.plazaRadius() * settings.plazaRadius();
        if (footprint.distanceSquaredTo(center) < plaza
                || existing.stream().anyMatch(lot -> lot.overlaps(footprint, settings.pathMargin()))
                || !ground.read(origin.x(), origin.z(), width, depth, heights)) {
            return null;
        }
        Arrays.sort(heights);
        if (heights[heights.length - 1] - heights[0] > settings.maxHeightSpread()) {
            return null;
        }
        int base = heights[heights.length / 2];
        long cost = 0;
        for (int height : heights) {
            cost += Math.abs(height - base);
        }
        return new Candidate(new Lot(building, new Position(origin.x(), base, origin.z()), width, depth), cost,
                distanceSquared(offset));
    }

    private static long distanceSquared(int[] offset) {
        return (long) offset[0] * offset[0] + (long) offset[1] * offset[1];
    }

    /**
     * The terrain around the center, each column read from the world at most once and kept in flat
     * arrays: planning looks at every column many times (once per candidate lot covering it).
     */
    private static final class Ground {

        private static final byte UNREAD = 0;
        private static final Surface[] SURFACES = Surface.values();

        private final Terrain terrain;
        private final int minX;
        private final int minZ;
        private final int size;
        private final int[] groundY;
        /** {@code 1 + surface ordinal}, or {@link #UNREAD}. */
        private final byte[] surface;

        Ground(Terrain terrain, Position center, int reach) {
            this.terrain = terrain;
            this.minX = center.x() - reach;
            this.minZ = center.z() - reach;
            this.size = 2 * reach + 1;
            this.groundY = new int[size * size];
            this.surface = new byte[size * size];
        }

        /** Fills {@code heights} with the area's ground heights; false as soon as a column is not buildable. */
        boolean read(int x0, int z0, int width, int depth, int[] heights) {
            int filled = 0;
            for (int dx = 0; dx < width; dx++) {
                for (int dz = 0; dz < depth; dz++) {
                    int index = index(x0 + dx, z0 + dz);
                    if (surface[index] == UNREAD) {
                        var column = terrain.column(x0 + dx, z0 + dz);
                        groundY[index] = column.groundY();
                        surface[index] = (byte) (1 + column.surface().ordinal());
                    }
                    if (SURFACES[surface[index] - 1] != Surface.BUILDABLE) {
                        return false;
                    }
                    heights[filled++] = groundY[index];
                }
            }
            return true;
        }

        private int index(int x, int z) {
            return (x - minX) * size + (z - minZ);
        }
    }
}
