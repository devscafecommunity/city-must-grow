package com.devscafe.citymustgrow.core.planning;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.planning.Terrain.Column;
import com.devscafe.citymustgrow.core.planning.Terrain.Surface;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.VillagePlan;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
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

    public LotPlanner(Settings settings) {
        this.settings = settings;
    }

    public Optional<Lot> plan(ResourceId building, int width, int depth, Position center, VillagePlan plan, Terrain terrain) {
        var memo = new HashMap<Long, Column>();
        Terrain cached = (x, z) -> memo.computeIfAbsent(key(x, z), unused -> terrain.column(x, z));
        var existing = plan.lots();
        return offsetsByRing().stream()
                .map(ring -> ring.stream()
                        .map(offset -> candidate(building, width, depth, center, offset, existing, cached))
                        .flatMap(Optional::stream)
                        .min(PREFERENCE))
                .flatMap(Optional::stream)
                .findFirst()
                .map(Candidate::lot);
    }

    /** Lot-center offsets within the village radius, grouped in rings two steps wide. */
    private List<List<int[]>> offsetsByRing() {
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
        return List.copyOf(rings.values());
    }

    private Optional<Candidate> candidate(ResourceId building, int width, int depth, Position center, int[] offset,
                                          List<Lot> existing, Terrain terrain) {
        var origin = new Position(center.x() + offset[0] - width / 2, center.y(), center.z() + offset[1] - depth / 2);
        var footprint = new Lot(building, origin, width, depth);
        long plaza = (long) settings.plazaRadius() * settings.plazaRadius();
        if (footprint.distanceSquaredTo(center) < plaza
                || existing.stream().anyMatch(lot -> lot.overlaps(footprint, settings.pathMargin()))) {
            return Optional.empty();
        }
        return ground(footprint, terrain).map(heights -> {
            int base = heights[heights.length / 2];
            long cost = IntStream.of(heights).mapToLong(height -> Math.abs(height - base)).sum();
            var lot = new Lot(building, new Position(origin.x(), base, origin.z()), width, depth);
            return new Candidate(lot, cost, distanceSquared(offset));
        });
    }

    /** Sorted ground heights of the lot, if it is all buildable and flat enough. */
    private Optional<int[]> ground(Lot lot, Terrain terrain) {
        var columns = IntStream.range(0, lot.width()).boxed()
                .flatMap(dx -> IntStream.range(0, lot.depth())
                        .mapToObj(dz -> terrain.column(lot.origin().x() + dx, lot.origin().z() + dz)))
                .toList();
        if (columns.stream().anyMatch(column -> column.surface() != Surface.BUILDABLE)) {
            return Optional.empty();
        }
        int[] heights = columns.stream().mapToInt(Column::groundY).sorted().toArray();
        boolean flatEnough = heights[heights.length - 1] - heights[0] <= settings.maxHeightSpread();
        return flatEnough ? Optional.of(heights) : Optional.empty();
    }

    private static long distanceSquared(int[] offset) {
        return (long) offset[0] * offset[0] + (long) offset[1] * offset[1];
    }

    private static long key(int x, int z) {
        return ((long) x << 32) ^ (z & 0xFFFFFFFFL);
    }
}
