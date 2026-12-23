package com.devscafe.citymustgrow.core.planning;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.planning.Terrain.Surface;
import com.devscafe.citymustgrow.core.village.Grounds;
import com.devscafe.citymustgrow.core.village.Land;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Placement;
import com.devscafe.citymustgrow.core.village.Plots;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.VillagePlan;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.IntStream;

/**
 * Chooses where the next building goes, on the village's {@link Land}. Candidate lots are tried ring
 * by ring outwards from the village center, so the village grows compactly around its plaza; within a ring the spot that
 * needs the least earth moved wins (then the closest, then x, z), so it also prefers flat land.
 * A village with {@link Avenues} grows along them instead: land counts as far from the square as
 * {@link Avenues#reach} says, so the rings stretch out in arms, and no lot is planned across an
 * avenue. The town hall and the plot set aside for it stand at the square: they are planned as in
 * a village with no avenues, whatever avenue leaves the square there.
 * A spot with a village path or road within {@link #STREET_REACH} counts as if it needed
 * {@link #OFF_STREET} fewer blocks moved than one without (R2.4: the village grows along its
 * streets), and no lot is planned within {@link #LAVA_REACH} of lava (R2.3).
 *
 * <p>A lot is valid when it stays out of the plaza, keeps a path's width from every other lot,
 * covers only buildable ground (no water, lava, buildings or roads; a wild tree is felled, a
 * {@link #FELL} more) and its ground varies by at most {@link Settings#maxHeightSpread()} blocks,
 * or for a large building somewhat more ({@link #levelEnough}); it is levelled at the median height.
 * Villagers must be able to walk in and out of it (playtest RP.2): of the ring of ground just
 * around it, at least half must be within a step ({@link #STEP}) of its base and dry, and so must at
 * least {@link #FRONT_ACCESS} columns on the side facing the center (where its door goes). A lot at
 * the bottom of a hole or on top of a pillar is never chosen.
 * A building nobody can walk to is worth nothing (playtest 2026-12-17): of the spots that would do,
 * the best one whose door a footpath can join to a way or the plaza ({@link Footpaths#reachable}:
 * felling trees, digging a ramp) is chosen; at most {@link #ACCESS_TRIES} are walked to per plan.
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
    /** How many spots that would do are walked to, per plan, looking for one a footpath can reach. */
    static final int ACCESS_TRIES = 24;
    /** What a tree to fell on the lot weighs, in blocks of earth moved: bare ground is preferred. */
    static final int FELL = 2;
    /**
     * A lot with a side this long or longer is a large building's (a castle, a cathedral): it may
     * stand on rougher ground ({@link #levelEnough}), or it would never find a place.
     */
    public static final int LARGE = 12;
    /** A large lot's ground may be this much under its level: the builder fills that much (two layers, the third its floor). */
    static final int LARGE_FILL = 3;
    /** A large lot's ground may be at most this much above its level, dug away as it is cleared. */
    static final int LARGE_CUT = 6;

    private final Settings settings;
    /** Lot-center offsets as far as any land reaches, ring by ring, of a village with no avenues; they depend on the settings only. */
    private final List<int[][]> rings;
    /** The avenues of the village at a center. */
    private final Function<Position, Avenues> avenues;

    /** A planner of villages with no avenues: they grow round their square. */
    public LotPlanner(Settings settings) {
        this(settings, center -> Avenues.NONE);
    }

    /** A planner of villages that grow along the avenues {@code avenues} gives for their center. */
    public LotPlanner(Settings settings, Function<Position, Avenues> avenues) {
        this.settings = settings;
        this.rings = offsetsByRing(settings, Avenues.NONE, Math.max(settings.maxRadius(), Land.MAX_REACH));
        this.avenues = java.util.Objects.requireNonNull(avenues, "avenues");
    }

    /** The avenues this planner keeps its lots off, for whoever lays the ways of the villages it plans. */
    public Function<Position, Avenues> avenues() {
        return avenues;
    }

    /** What a plan is tried over: the village's avenues, and the lot-center offsets of its land ring by ring, the nearest first. */
    private record Rings(Avenues streets, List<int[][]> offsets, int width) {

        /** The ring {@code lot} lies in, seen from {@code center}. */
        int of(Lot lot, Position center) {
            return (int) (streets.reach(lot.origin().x() + lot.width() / 2 - center.x(), lot.origin().z() + lot.depth() / 2 - center.z())
                    / width);
        }
    }

    /**
     * The rings {@code building} is tried in on {@code land}: those along the village's avenues, or,
     * for a village with none and for what stands at the square, those every village shares.
     */
    private Rings rings(Land land, ResourceId building) {
        var streets = atTheSquare(building) ? Avenues.NONE : avenues.apply(land.center());
        int width = 2 * settings.step();
        var offsets = streets.arms().isEmpty()
                ? rings.subList(0, Math.min(rings.size(), land.radius() / width + 1))
                : offsetsByRing(settings, streets, land.radius());
        return new Rings(streets, offsets, width);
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
        var access = new Access(ground, center, existing, ACCESS_TRIES);
        var tried = rings(land, building);
        Lot dry = null;
        int dryRing = -1;
        for (int ring : order(placement, existing, center, tried)) {
            if (dry != null && ring - dryRing > WATER_SEARCH_RINGS) {
                break;
            }
            var found = new ArrayList<Candidate>();
            for (var offset : tried.offsets().get(ring)) {
                if (!land.contains(center.x() + offset[0], center.z() + offset[1])) {
                    continue;
                }
                var candidate = candidate(building, width, depth, center, offset, existing, ground, heights, tried.streets(), why -> { });
                if (candidate != null) {
                    found.add(candidate);
                }
            }
            // By the water first if it wants water, then the preferred: the first one a path reaches.
            Comparator<Candidate> wetFirst = Comparator.comparing(
                    (Candidate candidate) -> !(placement == Placement.WATER && nearWater(candidate.lot(), ground)));
            found.sort(wetFirst.thenComparing(PREFERENCE));
            var reached = found.stream().filter(candidate -> access.reachable(candidate.lot())).findFirst();
            if (reached.isEmpty()) {
                continue;
            }
            var best = reached.get();
            boolean bestWet = placement == Placement.WATER && nearWater(best.lot(), ground);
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
    private List<Integer> order(Placement placement, List<Lot> existing, Position center, Rings tried) {
        int count = tried.offsets().size();
        var all = IntStream.range(0, count).boxed().toList();
        if (placement != Placement.EDGE || existing.isEmpty()) {
            return all;
        }
        int outermost = existing.stream().mapToInt(lot -> tried.of(lot, center)).max().orElse(0);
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
        var heights = new int[lot.width() * lot.depth()];
        int i = 0;
        for (int dx = 0; dx < lot.width(); dx++) {
            for (int dz = 0; dz < lot.depth(); dz++) {
                var column = terrain.column(lot.origin().x() + dx, lot.origin().z() + dz);
                if (!buildable(column.surface())) {
                    return false;
                }
                heights[i++] = column.groundY();
            }
        }
        Arrays.sort(heights);
        if (!levelEnough(heights, lot.width(), lot.depth())) {
            return false;
        }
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
                boolean free = buildable(column.surface()) || (ours || seat(grown)) && column.surface() == Surface.WAY;
                if (!free || !levelWith(column.groundY(), base, grown.width(), grown.depth())) {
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
        // A building grows into an avenue no more than it is built across one; one that stands across it already grows as it can.
        var streets = atTheSquare(old.building()) || avenues.apply(center).crosses(old) ? Avenues.NONE : avenues.apply(center);
        int fromX = Math.min(old.origin().x(), old.maxX() - width + 1);
        int toX = Math.max(old.origin().x(), old.maxX() - width + 1);
        int fromZ = Math.min(old.origin().z(), old.maxZ() - depth + 1);
        int toZ = Math.max(old.origin().z(), old.maxZ() - depth + 1);
        Candidate best = null;
        for (int x = fromX; x <= toX; x++) {
            for (int z = fromZ; z <= toZ; z++) {
                var lot = new Lot(building, new Position(x, base, z), width, depth);
                // A building that already stands on the plaza (the town hall at the center) grows where it is.
                long near = lot.distanceSquaredTo(center);
                if (near < plaza && near < old.distanceSquaredTo(center)
                        || streets.crosses(lot)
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
                boolean free = buildable(column.surface()) || seat(lot) && column.surface() == Surface.WAY;
                if (!free || !levelWith(column.groundY(), base, lot.width(), lot.depth())) {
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
    /**
     * Whether the lot is the town hall's, of any grade: it is the plaza's own building, and it
     * grows over the ways beside it (fourth playtest: a hall boxed in by a vanilla village's paths
     * on three sides could never become a manor, nor the manor a castle). The footpaths are laid
     * again round it.
     */
    private static boolean seat(Lot lot) {
        return com.devscafe.citymustgrow.core.village.VillageLevel.isTownHall(lot.building());
    }

    /** Whether the building is the town hall, of any grade, or the plot set aside for it: they stand at the square, whatever avenue leaves it there. */
    private static boolean atTheSquare(ResourceId building) {
        return com.devscafe.citymustgrow.core.village.VillageLevel.isTownHall(building)
                || building.equals(Plots.of(com.devscafe.citymustgrow.core.village.VillageLevel.TOWN_HALL));
    }

    /** Ground a lot may cover: bare natural ground, or a wild tree the builder fells. */
    static boolean buildable(Surface surface) {
        return surface == Surface.BUILDABLE || surface == Surface.TREE;
    }

    /**
     * Whether ground of these {@code heights} (sorted) is level enough for a lot this size, levelled
     * at their median: within {@link Settings#maxHeightSpread()} blocks for most buildings. A large
     * one ({@link #LARGE}) would never find such ground (fourth playtest: a capital by a river could
     * place neither its castle nor its cathedral), so its ground may lie up to {@link #LARGE_FILL}
     * under its level, what the builder fills, and higher above it, dug away: two blocks and one
     * more for every eight of its longer side, {@link #LARGE_CUT} at most.
     */
    boolean levelEnough(int[] heights, int width, int depth) {
        int lowest = heights[0];
        int highest = heights[heights.length - 1];
        int longest = Math.max(width, depth);
        if (longest < LARGE) {
            return highest - lowest <= settings.maxHeightSpread();
        }
        int base = heights[heights.length / 2];
        int cut = Math.min(LARGE_CUT, settings.maxHeightSpread() + longest / 8);
        return base - lowest <= LARGE_FILL && highest - base <= cut;
    }

    /**
     * Whether ground at {@code ground} may be levelled to {@code base} under a lot this size: within
     * {@link Settings#maxHeightSpread()} for most buildings, as {@link #levelEnough} for a large one.
     */
    boolean levelWith(int ground, int base, int width, int depth) {
        int longest = Math.max(width, depth);
        if (longest < LARGE) {
            return Math.abs(ground - base) <= settings.maxHeightSpread();
        }
        return base - ground <= LARGE_FILL && ground - base <= Math.min(LARGE_CUT, settings.maxHeightSpread() + longest / 8);
    }

    static boolean reachable(Lot lot, int base, Optional<Position> center, java.util.function.BiFunction<Integer, Integer, Terrain.Column> columns) {
        int x0 = lot.origin().x() - 1;
        int z0 = lot.origin().z() - 1;
        int x1 = lot.origin().x() + lot.width();
        int z1 = lot.origin().z() + lot.depth();
        var facing = center.map(toward -> front(lot, toward)).orElse(new int[] {0, 0});
        int frontDx = facing[0];
        int frontDz = facing[1];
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
        // A large building dug into a slope is walked into on its lower sides and its front: a third will do.
        boolean large = Math.max(lot.width(), lot.depth()) >= LARGE;
        return (large ? 3 * walkable >= rim : 2 * walkable >= rim) && (center.isEmpty() || front >= FRONT_ACCESS);
    }

    /** The side of the lot whose outward direction points most toward {@code center}: {@code {dx, dz}}. */
    static int[] front(Lot lot, Position center) {
        double toX = center.x() - (lot.origin().x() + (lot.width() - 1) / 2.0);
        double toZ = center.z() - (lot.origin().z() + (lot.depth() - 1) / 2.0);
        if (Math.abs(toX) >= Math.abs(toZ)) {
            return new int[] {toX >= 0 ? 1 : -1, 0};
        }
        return new int[] {0, toZ >= 0 ? 1 : -1};
    }

    /** How many spots that would do the debug's {@link #whyNoRoom} walks to. */
    static final int WHY_ACCESS_TRIES = 64;

    /**
     * Whether a footpath can reach a lot's door, its front facing the center, at its floor: over
     * the planned lots' ground, round them all (a plot set aside is reached anyhow, nobody lives on
     * it). At most {@code tries} lots are walked to, then no more is reachable: planning stays cheap.
     */
    private static final class Access {

        private final Footpaths.Ground walk;
        private final Position center;
        private final List<Lot> others;
        private int tries;

        Access(Ground ground, Position center, List<Lot> existing, int tries) {
            this.walk = walkOver(ground);
            this.center = center;
            this.others = existing.stream().filter(lot -> !Plots.isPlot(lot)).toList();
            this.tries = tries;
        }

        boolean reachable(Lot lot) {
            if (Plots.isPlot(lot)) {
                return true;
            }
            if (tries <= 0) {
                return false;
            }
            tries--;
            var front = front(lot, center);
            var door = Footpaths.outside(lot, Optional.empty(), front[0], front[1]);
            var lots = new ArrayList<>(others);
            lots.add(lot);
            return Footpaths.reachable(door, lot.origin().y(), center, Footpaths.PLAZA_RADIUS, lots, walk);
        }

        /** For {@link #whyNoRoom}: {@code fits}, {@code no way}, or unchecked once the tries are spent. */
        String why(Lot lot) {
            if (tries <= 0 && !Plots.isPlot(lot)) {
                return "fits, way unchecked";
            }
            return reachable(lot) ? "fits" : "no way";
        }
    }

    /**
     * The ground as a footpath walks it: natural ground (bare, or under a wild tree it fells) may be
     * graded; a way is joined; something built is walked on as it stands; water is bridged.
     */
    private static Footpaths.Ground walkOver(Ground ground) {
        return Footpaths.over(ground::column);
    }

    /**
     * Lot-center offsets as far as {@code radius} from the center, grouped in rings two steps wide
     * by how far from the square {@code streets} count them ({@link Avenues#reach}): the nearest first.
     */
    private static List<int[][]> offsetsByRing(Settings settings, Avenues streets, int radius) {
        int ringWidth = 2 * settings.step();
        int steps = radius / settings.step();
        var rings = new ArrayList<List<int[]>>();
        for (int i = -steps; i <= steps; i++) {
            for (int j = -steps; j <= steps; j++) {
                int[] offset = {i * settings.step(), j * settings.step()};
                if (distanceSquared(offset) > (long) radius * radius) {
                    continue;
                }
                int ring = (int) (streets.reach(offset[0], offset[1]) / ringWidth);
                while (rings.size() <= ring) {
                    rings.add(new ArrayList<>());
                }
                rings.get(ring).add(offset);
            }
        }
        return rings.stream().map(ring -> ring.toArray(int[][]::new)).toList();
    }

    /** The lot centered at {@code offset}, levelled, or null if it cannot go there. */
    /**
     * Why a building this size finds no lot on the village's land: of every place tried, how many
     * were refused for what (the first reason found at each): {@code plaza}, {@code lot} (too near
     * another), {@code avenue} (across one), {@code ground:<surface>} (a column of it under the lot), {@code steep},
     * {@code no access}, {@code lava}, {@code no way} (no footpath could reach it); and {@code fits}
     * for those that would do ({@code fits, way unchecked} past {@link #WHY_ACCESS_TRIES}). For the debug
     * command and the playtests: the first look when a village says it has no room.
     */
    public Map<String, Long> whyNoRoom(ResourceId building, int width, int depth, Land land, VillagePlan plan, Terrain terrain) {
        var center = land.center();
        var ground = new Ground(terrain, center, land.radius() + Math.max(width, depth) + WATER_REACH + 1);
        var heights = new int[width * depth];
        var access = new Access(ground, center, plan.lots(), WHY_ACCESS_TRIES);
        var why = new TreeMap<String, Long>();
        var tried = rings(land, building);
        for (int ring : order(Placement.CENTER, plan.lots(), center, tried)) {
            for (var offset : tried.offsets().get(ring)) {
                if (!land.contains(center.x() + offset[0], center.z() + offset[1])) {
                    continue;
                }
                var refused = new String[1];
                var candidate = candidate(building, width, depth, center, offset, plan.lots(), ground, heights, tried.streets(),
                        reason -> refused[0] = reason);
                why.merge(candidate == null ? refused[0] : access.why(candidate.lot()), 1L, Long::sum);
            }
        }
        return why;
    }

    private Candidate candidate(ResourceId building, int width, int depth, Position center, int[] offset,
                                List<Lot> existing, Ground ground, int[] heights, Avenues streets,
                                java.util.function.Consumer<String> why) {
        var origin = new Position(center.x() + offset[0] - width / 2, center.y(), center.z() + offset[1] - depth / 2);
        var footprint = new Lot(building, origin, width, depth);
        long plaza = (long) settings.plazaRadius() * settings.plazaRadius();
        if (footprint.distanceSquaredTo(center) < plaza) {
            why.accept("plaza");
            return null;
        }
        if (existing.stream().anyMatch(lot -> lot.overlaps(footprint, settings.pathMargin()))) {
            why.accept("lot");
            return null;
        }
        if (streets.crosses(footprint)) {
            why.accept("avenue");
            return null;
        }
        if (!ground.read(origin.x(), origin.z(), width, depth, heights)) {
            why.accept("ground:" + ground.refused().name().toLowerCase(java.util.Locale.ROOT));
            return null;
        }
        int trees = ground.trees();
        Arrays.sort(heights);
        if (!levelEnough(heights, width, depth)) {
            why.accept("steep");
            return null;
        }
        int base = heights[heights.length / 2];
        if (!reachable(new Lot(building, origin, width, depth), base, Optional.of(center), ground::column)) {
            why.accept("no access");
            return null;
        }
        long cost = 0;
        for (int height : heights) {
            cost += Math.abs(height - base);
        }
        int around = surroundings(footprint, ground);
        if ((around & NEAR_LAVA) != 0) {
            why.accept("lava");
            return null;
        }
        if ((around & ON_STREET) == 0) {
            cost += OFF_STREET;
        }
        cost += (long) trees * FELL;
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

        /** Trees on the area last {@link #read}. */
        private int trees;
        /** What refused the area last {@link #read}, if it was refused. */
        private Surface refused = Surface.BUILDABLE;

        Surface refused() {
            return refused;
        }

        /** Fills {@code heights} with the area's ground heights; false as soon as a column is not buildable. */
        boolean read(int x0, int z0, int width, int depth, int[] heights) {
            int filled = 0;
            trees = 0;
            for (int dx = 0; dx < width; dx++) {
                for (int dz = 0; dz < depth; dz++) {
                    int index = index(x0 + dx, z0 + dz);
                    if (surface[index] == UNREAD) {
                        var column = terrain.column(x0 + dx, z0 + dz);
                        groundY[index] = column.groundY();
                        surface[index] = (byte) (1 + column.surface().ordinal());
                    }
                    var kind = SURFACES[surface[index] - 1];
                    if (!buildable(kind)) {
                        refused = kind;
                        return false;
                    }
                    if (kind == Surface.TREE) {
                        trees++;
                    }
                    heights[filled++] = groundY[index];
                }
            }
            return true;
        }

        int trees() {
            return trees;
        }

        /** Columns past the area (a footpath walks further than lots go), read once too. */
        private final Map<Long, Terrain.Column> beyond = new LinkedHashMap<>();

        /** One column, read from the world at most once. */
        Terrain.Column column(int x, int z) {
            if (x < minX || z < minZ || x >= minX + size || z >= minZ + size) {
                return beyond.computeIfAbsent(((long) x << 32) ^ (z & 0xFFFFFFFFL), key -> terrain.column(x, z));
            }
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
