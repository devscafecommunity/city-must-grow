package com.devscafe.citymustgrow.core.planning;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.planning.Terrain.Surface;
import com.devscafe.citymustgrow.core.village.Grounds;
import com.devscafe.citymustgrow.core.village.Land;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Placement;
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
 * Chooses where the next building goes, on the village's {@link Land}. Candidate lots are tried ring
 * by ring outwards from the village center, so the village grows compactly around its plaza; within a ring the spot that
 * needs the least earth moved wins (then the closest, then x, z), so it also prefers flat land.
 * A spot with a village path or road within {@link #STREET_REACH} counts as if it needed
 * {@link #OFF_STREET} fewer blocks moved than one without (R2.4: the village grows along its
 * streets), and no lot is planned within {@link #LAVA_REACH} of lava (R2.3).
 *
 * <p>A lot is valid when it stays out of the plaza, keeps a path's width from every other lot,
 * covers only buildable ground (no water, lava, buildings, roads or trees) and its ground varies
 * by at most {@link Settings#maxHeightSpread()} blocks; it is levelled at the median height.
 * Villagers must be able to walk in and out of it (playtest RP.2): of the ring of ground just
 * around it, at least half must be within a step ({@link #STEP}) of its base and dry, and so must at
 * least {@link #FRONT_ACCESS} columns on the side facing the center (where its door goes). A lot at
 * the bottom of a hole or on top of a pillar is never chosen.
 * Pure and deterministic; every terrain column is read at most once per call.
 */
public final class LotPlanner {

    /**
     * Distances in blocks. {@code maxRadius} is how far from the center a village builds when the
     * caller gives no {@link Land} (a round one of that radius is used, {@link #heart}).
     */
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

    /** How far up or down a villager steps on its own. */
    static final int STEP = 1;
    /** Walkable columns needed on the side facing the center. */
    static final int FRONT_ACCESS = 2;
    /** A farm is "by water" with water this many blocks from its lot. */
    static final int WATER_REACH = 4;
    /** How many rings past the first free one a farm looks for water. */
    static final int WATER_SEARCH_RINGS = 3;
    /** No lot within this many blocks of lava (R2.3). */
    public static final int LAVA_REACH = 2;
    /** A lot "on a street" has a path or road this many blocks from it (R2.4). */
    public static final int STREET_REACH = 2;
    /** What being off the streets weighs, in blocks of earth moved (R2.4). */
    public static final int OFF_STREET = 6;

    private final Settings settings;
    /** Lot-center offsets as far as any land reaches, ring by ring; they depend on the settings only. */
    private final List<int[][]> rings;

    public LotPlanner(Settings settings) {
        this.settings = settings;
        this.rings = offsetsByRing(settings);
    }

    public Optional<Lot> plan(ResourceId building, int width, int depth, Position center, VillagePlan plan, Terrain terrain) {
        return plan(building, width, depth, center, plan, terrain, Placement.CENTER);
    }

    /**
     * The lot for a building of this {@link Placement}: {@link Placement#CENTER} takes the first
     * ring with room; {@link Placement#EDGE} starts from the ring just past the outermost lot;
     * {@link Placement#WATER} looks a few rings further ({@link #WATER_SEARCH_RINGS}) for a spot by
     * water ({@link #WATER_REACH}) and settles for the nearest spot if there is none.
     */
    public Optional<Lot> plan(ResourceId building, int width, int depth, Position center, VillagePlan plan, Terrain terrain,
                              Placement placement) {
        return plan(building, width, depth, heart(center), plan, terrain, placement);
    }

    /** The round land a village at {@code center} builds on when nothing says how far it reaches. */
    public Land heart(Position center) {
        return Land.around(center, settings.maxRadius());
    }

    /**
     * As {@link #plan(ResourceId, int, int, Position, VillagePlan, Terrain, Placement)}, on the
     * village's {@code land}: a lot goes only where its middle column is the village's.
     */
    public Optional<Lot> plan(ResourceId building, int width, int depth, Land land, VillagePlan plan, Terrain terrain,
                              Placement placement) {
        var center = land.center();
        var ground = new Ground(terrain, center, land.radius() + Math.max(width, depth) + WATER_REACH + 1);
        var existing = plan.lots();
        var heights = new int[width * depth];
        Lot dry = null;
        int dryRing = -1;
        for (int ring : order(placement, existing, center, land)) {
            if (dry != null && ring - dryRing > WATER_SEARCH_RINGS) {
                break;
            }
            Candidate best = null;
            boolean bestWet = false;
            for (var offset : rings.get(ring)) {
                if (!land.contains(center.x() + offset[0], center.z() + offset[1])) {
                    continue;
                }
                var candidate = candidate(building, width, depth, center, offset, existing, ground, heights);
                if (candidate == null) {
                    continue;
                }
                boolean wet = placement == Placement.WATER && nearWater(candidate.lot(), ground);
                if (best == null || (wet && !bestWet) || (wet == bestWet && PREFERENCE.compare(candidate, best) < 0)) {
                    best = candidate;
                    bestWet = wet;
                }
            }
            if (best == null) {
                continue;
            }
            if (placement != Placement.WATER || bestWet) {
                return Optional.of(best.lot());
            }
            if (dry == null) {
                dry = best.lot();
                dryRing = ring;
            }
        }
        return Optional.ofNullable(dry);
    }

    /**
     * The order rings are tried in, as far as the land reaches: outwards, or for the edge from
     * just past the outermost lot.
     */
    private List<Integer> order(Placement placement, List<Lot> existing, Position center, Land land) {
        int ringWidth = 2 * settings.step();
        int count = Math.min(rings.size(), land.radius() / ringWidth + 1);
        var all = IntStream.range(0, count).boxed().toList();
        if (placement != Placement.EDGE || existing.isEmpty()) {
            return all;
        }
        int outermost = existing.stream()
                .mapToInt(lot -> (int) (Math.sqrt(lot.distanceSquaredTo(center)) / ringWidth))
                .max().orElse(0);
        int target = Math.min(count - 1, outermost + 1);
        return all.stream()
                .sorted(Comparator.comparingInt((Integer ring) -> ring >= target ? ring - target : count + target - ring))
                .toList();
    }

    private static boolean nearWater(Lot lot, Ground ground) {
        for (int x = lot.origin().x() - WATER_REACH; x <= lot.maxX() + WATER_REACH; x++) {
            for (int z = lot.origin().z() - WATER_REACH; z <= lot.maxZ() + WATER_REACH; z++) {
                if (ground.column(x, z).surface() == Surface.WATER) {
                    return true;
                }
            }
        }
        return false;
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
        if (highest - lowest > settings.maxHeightSpread()) {
            return false;
        }
        var heights = new int[lot.width() * lot.depth()];
        int i = 0;
        for (int dx = 0; dx < lot.width(); dx++) {
            for (int dz = 0; dz < lot.depth(); dz++) {
                heights[i++] = terrain.column(lot.origin().x() + dx, lot.origin().z() + dz).groundY();
            }
        }
        Arrays.sort(heights);
        return reachable(lot, heights[heights.length / 2], Optional.empty(), terrain::column);
    }

    /**
     * Whether the building on {@code old} may grow into {@code grown} where it stands, its
     * {@code grounds} (the box it set aside to grow on, {@link Grounds})
     * given: {@code grown} keeps a path's width from every lot but the old one and its grounds, and
     * whatever it takes beyond the old lot is within {@link Settings#maxHeightSpread()} of its height
     * and natural ground, or, on its grounds, a way the village laid across them meanwhile, which the
     * building now covers. Unlike {@link #enlarge}, the plaza is not kept clear: this is how the
     * town hall, which holds the bell, grows.
     */
    public boolean fitsGrown(Lot grown, Lot old, Optional<Lot> grounds, VillagePlan plan, Terrain terrain) {
        int base = old.origin().y();
        if (plan.lots().stream()
                .filter(lot -> !lot.equals(old) && !Grounds.isGrounds(lot))
                .anyMatch(lot -> lot.overlaps(grown, settings.pathMargin()))) {
            return false;
        }
        if (plan.lots().stream()
                .filter(Grounds::isGrounds)
                .filter(lot -> grounds.filter(area -> Grounds.holds(area, lot)).isEmpty())
                .anyMatch(lot -> lot.overlaps(grown, 0))) {
            // Another building's grounds.
            return false;
        }
        for (int x = grown.origin().x(); x <= grown.maxX(); x++) {
            for (int z = grown.origin().z(); z <= grown.maxZ(); z++) {
                if (x >= old.origin().x() && x <= old.maxX() && z >= old.origin().z() && z <= old.maxZ()) {
                    continue;
                }
                int atX = x;
                int atZ = z;
                boolean ours = grounds.filter(area -> atX >= area.origin().x() && atX <= area.maxX()
                        && atZ >= area.origin().z() && atZ <= area.maxZ()).isPresent();
                var column = terrain.column(x, z);
                boolean free = column.surface() == Surface.BUILDABLE || ours && column.surface() == Surface.WAY;
                if (!free || Math.abs(column.groundY() - base) > settings.maxHeightSpread()) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * The lot of {@code width} by {@code depth} for a building improved where it stands: it holds
     * the {@code old} lot (or lies within it, if smaller), at the same height, and whatever it takes
     * beyond the old lot is free, natural, dry ground within {@link Settings#maxHeightSpread()} of
     * that height, out of the plaza and a path's width from every other lot: never a way, a tree
     * or a neighbour's garden. Of the spots that fit, the one with the least earth to move wins,
     * then the one reaching furthest from the center (the village's streets stay clear). Empty if
     * the building cannot grow there.
     */
    public Optional<Lot> enlarge(Lot old, ResourceId building, int width, int depth, Position center, VillagePlan plan,
                                 Terrain terrain) {
        return enlarge(old, Optional.empty(), building, width, depth, center, plan, terrain);
    }

    /**
     * As {@link #enlarge}, the building taking the ground of its neighbour too: the lot found
     * reaches into {@code neighbour}'s lot or its margin (it could not be without it gone), and the
     * neighbour's ground, built on today, counts as free at the height it was levelled to.
     */
    public Optional<Lot> enlargeOver(Lot old, Lot neighbour, ResourceId building, int width, int depth, Position center,
                                     VillagePlan plan, Terrain terrain) {
        return enlarge(old, Optional.of(neighbour), building, width, depth, center, plan, terrain);
    }

    private Optional<Lot> enlarge(Lot old, Optional<Lot> absorbed, ResourceId building, int width, int depth, Position center,
                                  VillagePlan plan, Terrain terrain) {
        int base = old.origin().y();
        long plaza = (long) settings.plazaRadius() * settings.plazaRadius();
        if (absorbed.filter(lot -> Math.abs(lot.origin().y() - base) > settings.maxHeightSpread()).isPresent()) {
            return Optional.empty();
        }
        var others = plan.lots().stream().filter(lot -> !lot.equals(old) && !absorbed.filter(lot::equals).isPresent()).toList();
        int fromX = Math.min(old.origin().x(), old.maxX() - width + 1);
        int toX = Math.max(old.origin().x(), old.maxX() - width + 1);
        int fromZ = Math.min(old.origin().z(), old.maxZ() - depth + 1);
        int toZ = Math.max(old.origin().z(), old.maxZ() - depth + 1);
        Candidate best = null;
        for (int x = fromX; x <= toX; x++) {
            for (int z = fromZ; z <= toZ; z++) {
                var lot = new Lot(building, new Position(x, base, z), width, depth);
                if (lot.distanceSquaredTo(center) < plaza
                        || others.stream().anyMatch(other -> other.overlaps(lot, settings.pathMargin()))
                        || absorbed.filter(gone -> !gone.overlaps(lot, settings.pathMargin())).isPresent()) {
                    continue;
                }
                long cost = newGround(lot, old, absorbed, base, terrain);
                if (cost < 0) {
                    continue;
                }
                long midX = 2L * x + width - 1 - 2L * center.x();
                long midZ = 2L * z + depth - 1 - 2L * center.z();
                var candidate = new Candidate(lot, cost, -(midX * midX + midZ * midZ));
                if (best == null || PREFERENCE.compare(candidate, best) < 0) {
                    best = candidate;
                }
            }
        }
        return Optional.ofNullable(best).map(Candidate::lot);
    }

    /** Blocks of earth to move on the columns of {@code lot} outside {@code old}; -1 if one of them cannot be built on. */
    private long newGround(Lot lot, Lot old, Optional<Lot> absorbed, int base, Terrain terrain) {
        long cost = 0;
        for (int x = lot.origin().x(); x <= lot.maxX(); x++) {
            for (int z = lot.origin().z(); z <= lot.maxZ(); z++) {
                if (x >= old.origin().x() && x <= old.maxX() && z >= old.origin().z() && z <= old.maxZ()) {
                    continue;
                }
                int atX = x;
                int atZ = z;
                var joined = absorbed.filter(gone -> atX >= gone.origin().x() && atX <= gone.maxX()
                        && atZ >= gone.origin().z() && atZ <= gone.maxZ());
                if (joined.isPresent()) {
                    // The neighbour's own ground: levelled when it was built, free once it is down.
                    cost += Math.abs(joined.get().origin().y() - base);
                    continue;
                }
                var column = terrain.column(x, z);
                if (column.surface() != Surface.BUILDABLE || Math.abs(column.groundY() - base) > settings.maxHeightSpread()) {
                    return -1;
                }
                cost += Math.abs(column.groundY() - base);
            }
        }
        return cost;
    }

    /**
     * Whether villagers can walk to and from the lot levelled at {@code base}: at least half of the
     * ring of columns around it, and {@link #FRONT_ACCESS} on the side facing {@code center} if
     * known, are dry and within {@link #STEP} of the base.
     */
    static boolean reachable(Lot lot, int base, Optional<Position> center, java.util.function.BiFunction<Integer, Integer, Terrain.Column> columns) {
        int x0 = lot.origin().x() - 1;
        int z0 = lot.origin().z() - 1;
        int x1 = lot.origin().x() + lot.width();
        int z1 = lot.origin().z() + lot.depth();
        // The side whose outward direction points most toward the center.
        int frontDx = 0;
        int frontDz = 0;
        if (center.isPresent()) {
            double toX = center.get().x() - (lot.origin().x() + (lot.width() - 1) / 2.0);
            double toZ = center.get().z() - (lot.origin().z() + (lot.depth() - 1) / 2.0);
            if (Math.abs(toX) >= Math.abs(toZ)) {
                frontDx = toX >= 0 ? 1 : -1;
            } else {
                frontDz = toZ >= 0 ? 1 : -1;
            }
        }
        int rim = 0;
        int walkable = 0;
        int front = 0;
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                boolean edge = x == x0 || x == x1 || z == z0 || z == z1;
                boolean corner = (x == x0 || x == x1) && (z == z0 || z == z1);
                if (!edge || corner) {
                    continue; // corners cannot be walked to from the lot
                }
                rim++;
                var column = columns.apply(x, z);
                if (column.surface() == Surface.WATER || column.surface() == Surface.LAVA
                        || Math.abs(column.groundY() - base) > STEP) {
                    continue;
                }
                walkable++;
                boolean onFront = (frontDx == 1 && x == x1) || (frontDx == -1 && x == x0)
                        || (frontDz == 1 && z == z1) || (frontDz == -1 && z == z0);
                if (onFront) {
                    front++;
                }
            }
        }
        return 2 * walkable >= rim && (center.isEmpty() || front >= FRONT_ACCESS);
    }

    /** Lot-center offsets as far as a land may reach, grouped in rings two steps wide. */
    private static List<int[][]> offsetsByRing(Settings settings) {
        int radius = Math.max(settings.maxRadius(), Land.MAX_REACH);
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
        if (!reachable(new Lot(building, origin, width, depth), base, Optional.of(center), ground::column)) {
            return null;
        }
        long cost = 0;
        for (int height : heights) {
            cost += Math.abs(height - base);
        }
        int around = surroundings(footprint, ground);
        if ((around & NEAR_LAVA) != 0) {
            return null;
        }
        if ((around & ON_STREET) == 0) {
            cost += OFF_STREET;
        }
        return new Candidate(new Lot(building, new Position(origin.x(), base, origin.z()), width, depth), cost,
                distanceSquared(offset));
    }

    private static final int NEAR_LAVA = 1;
    private static final int ON_STREET = 2;

    /**
     * What lies just around the lot: {@link #NEAR_LAVA} if lava is within {@link #LAVA_REACH},
     * {@link #ON_STREET} if a path or road is within {@link #STREET_REACH}. Reads the band around
     * the lot only (its own columns were all buildable).
     */
    private static int surroundings(Lot lot, Ground ground) {
        int reach = Math.max(LAVA_REACH, STREET_REACH);
        int flags = 0;
        for (int x = lot.origin().x() - reach; x <= lot.maxX() + reach; x++) {
            for (int z = lot.origin().z() - reach; z <= lot.maxZ() + reach; z++) {
                boolean inside = x >= lot.origin().x() && x <= lot.maxX() && z >= lot.origin().z() && z <= lot.maxZ();
                if (inside) {
                    continue;
                }
                var surface = ground.column(x, z).surface();
                int away = Math.max(Math.max(lot.origin().x() - x, x - lot.maxX()), Math.max(lot.origin().z() - z, z - lot.maxZ()));
                if (surface == Surface.LAVA && away <= LAVA_REACH) {
                    return NEAR_LAVA;
                }
                if (surface == Surface.WAY && away <= STREET_REACH) {
                    flags |= ON_STREET;
                }
            }
        }
        return flags;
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

        /** One column, read from the world at most once. */
        Terrain.Column column(int x, int z) {
            int index = index(x, z);
            if (surface[index] == UNREAD) {
                var column = terrain.column(x, z);
                groundY[index] = column.groundY();
                surface[index] = (byte) (1 + column.surface().ordinal());
            }
            return new Terrain.Column(groundY[index], SURFACES[surface[index] - 1]);
        }

        private int index(int x, int z) {
            return (x - minX) * size + (z - minZ);
        }
    }
}
