package com.devscafe.citymustgrow.core.planning;

import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.PriorityQueue;

/**
 * The footpath from a building's door to the village's ways: the shortest walk over open ground
 * to the nearest path (a road, a lane, another footpath) or to the plaza around the center. It
 * goes round every lot (never through a house or a field) and climbs at most one block per step.
 * A house nobody can walk to is a trap for its villagers at night (third playtest), so every
 * finished building gets one. Pure: the world is read through {@link Ground}.
 *
 * <p>Where water cuts the building off from every way (no walk round it within reach), the path
 * crosses it: its columns over water are a bridge ({@link #bridges}), at the water's surface,
 * which the cartographer builds. The crossing is kept as short as it can be.
 *
 * <p>Paths are safe to walk at night (playtest: a path ran along a ditch by the water): the walk
 * keeps away from edges ({@link #EDGE_COST}: a drop of two or more, or water, beside the column)
 * and from climbing where it can; a one-column dip in the path is filled ({@link #smooth}); and
 * where a drop is left beside the path, a railing guards it ({@link #railings}).
 *
 * <p>A house nobody can walk to is worth nothing (playtest 2026-12-17: one stood in a pit, another
 * among trunks): where the ground is natural ({@link Ground#diggable}) the path is graded, dug down
 * as much as {@link #CUT} or made up as much as {@link #FILL} blocks, so a bank too high to climb
 * becomes a ramp; a wild tree in the way ({@link Ground#felled}) is felled. Both cost more than
 * walking ({@link #DIG_COST}, {@link #FELL_COST}), so a short way round is still preferred. A way
 * is never graded: the path climbs to it.
 */
public final class Footpaths {

    /** The ground the path walks on, column by column. */
    public interface Ground {

        /** The height of the walking surface at the column, empty where nobody walks (water, lava, a wall). */
        OptionalInt height(int x, int z);

        /** Whether the column is already a way (a path block, a road): the footpath joins it there. */
        boolean isPath(int x, int z);

        /**
         * Where a bridge could cross the column: the height of the water's surface, empty where
         * there is no water to bridge (dry land, lava, too deep a drop). None by default.
         */
        default OptionalInt water(int x, int z) {
            return OptionalInt.empty();
        }

        /**
         * The ground under a wild tree standing on the column, which the builder fells for the path;
         * empty where no tree stands (its {@link #height} is then the ground itself). None by default.
         */
        default OptionalInt felled(int x, int z) {
            return OptionalInt.empty();
        }

        /** Whether the column's ground is natural: the builder may dig it down or make it up for the path. No by default. */
        default boolean diggable(int x, int z) {
            return false;
        }
    }

    /** Within this distance of the village's center the plaza counts as a way: a footpath may end there. */
    public static final int PLAZA_RADIUS = 4;
    /** The farthest a footpath reaches, in steps: past that the building waits for the roads to come. */
    public static final int MAX_LENGTH = 48;
    /** A column of bridge counts as this many steps of walk, so crossings stay short. */
    static final int BRIDGE_COST = 3;
    /** The longest bridge a footpath asks for. */
    public static final int MAX_SPAN = 12;
    /** Walking by an edge (a drop or water beside the column) costs this many steps more. */
    static final int EDGE_COST = 3;
    /** Stepping up or down a block costs this many steps more. */
    static final int CLIMB_COST = 1;
    /** A drop this deep beside the path is an edge to guard. */
    public static final int DROP = 2;
    /** The most the path digs into natural ground, in blocks. */
    public static final int CUT = 2;
    /** The most soil the path is made up with over natural ground, in blocks. */
    public static final int FILL = 2;
    /** Each block dug or made up costs this many steps more. */
    static final int DIG_COST = 2;
    /** Felling a tree in the way costs this many steps more. */
    static final int FELL_COST = 4;
    private static final int[][] STEPS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private Footpaths() {
    }

    /**
     * The columns of the footpath from {@code door} (just outside the building), the door's column
     * first, to the last one before the way it joins; empty when the door already opens onto a
     * way, or when no way can be reached within {@link #MAX_LENGTH} steps.
     */
    public static List<Position> plan(Position door, Position center, int plazaRadius, List<Lot> lots, Ground ground) {
        var natural = natural(door.x(), door.z(), ground);
        if (natural.isEmpty()) {
            return List.of();
        }
        return plan(door, natural.getAsInt(), center, plazaRadius, lots, ground);
    }

    /**
     * As {@link #plan(Position, Position, int, List, Ground)}, leaving the door at {@code floor}, the
     * height of the building's floor: the door's column is graded to it where its ground allows
     * ({@link #CUT}, {@link #FILL}), else the path starts on the ground as it is.
     */
    public static List<Position> plan(Position door, int floor, Position center, int plazaRadius, List<Lot> lots, Ground ground) {
        var first = start(door, floor, lots, ground);
        if (first.isEmpty() || reached(first.get(), center, plazaRadius, ground)) {
            return List.of();
        }
        return walk(first.get(), center, plazaRadius, lots, ground);
    }

    /**
     * Whether a building whose door opens at {@code door}, its floor at {@code floor}, can be walked
     * to: its door opens onto a way or the plaza, or a footpath ({@link #plan}) can be made from it.
     */
    public static boolean reachable(Position door, int floor, Position center, int plazaRadius, List<Lot> lots, Ground ground) {
        var first = start(door, floor, lots, ground);
        return first.isPresent()
                && (reached(first.get(), center, plazaRadius, ground) || !walk(first.get(), center, plazaRadius, lots, ground).isEmpty());
    }

    /** The columns of {@code path} where a wild tree stands, to be felled: in walking order. */
    public static List<Position> felled(List<Position> path, Ground ground) {
        return path.stream()
                .filter(at -> ground.height(at.x(), at.z()).isEmpty() && ground.felled(at.x(), at.z()).isPresent())
                .toList();
    }

    /** The first column of the path: the door's, at the floor if its ground can be graded to it. */
    private static Optional<Position> start(Position door, int floor, List<Lot> lots, Ground ground) {
        var natural = natural(door.x(), door.z(), ground);
        if (natural.isEmpty() || inside(lots, door.x(), door.z())) {
            return Optional.empty();
        }
        int y = gradable(door.x(), door.z(), natural.getAsInt(), floor, ground) ? floor : natural.getAsInt();
        return Optional.of(new Position(door.x(), y, door.z()));
    }

    /** The ground of the column: where one walks, or under the wild tree standing there. */
    private static OptionalInt natural(int x, int z, Ground ground) {
        var height = ground.height(x, z);
        return height.isPresent() ? height : ground.felled(x, z);
    }

    /** Whether the path may run at {@code y} over the column whose ground is at {@code natural}. */
    private static boolean gradable(int x, int z, int natural, int y, Ground ground) {
        return y == natural || (y >= natural - CUT && y <= natural + FILL && ground.diggable(x, z) && !ground.isPath(x, z));
    }

    /** The cheapest walk from {@code first}: over land, else crossing water by a bridge short enough. */
    private static List<Position> walk(Position first, Position center, int plazaRadius, List<Lot> lots, Ground ground) {
        var overLand = search(first, center, plazaRadius, lots, ground, false);
        if (!overLand.isEmpty()) {
            return overLand;
        }
        var bridged = search(first, center, plazaRadius, lots, ground, true);
        return bridges(bridged, ground).size() <= MAX_SPAN ? bridged : List.of();
    }

    /**
     * The path with its dips filled: a column lower than the columns before and after it is raised
     * to the lower of them, so nobody walks down into a hole and up again.
     */
    public static List<Position> smooth(List<Position> path) {
        var smoothed = new ArrayList<>(path);
        for (int i = 1; i + 1 < smoothed.size(); i++) {
            var at = smoothed.get(i);
            int before = smoothed.get(i - 1).y();
            int after = smoothed.get(i + 1).y();
            if (at.y() < before && at.y() < after) {
                smoothed.set(i, new Position(at.x(), Math.min(before, after), at.z()));
            }
        }
        return List.copyOf(smoothed);
    }

    /**
     * Where a railing guards the path: beside each column (not on the path, not in a lot) whose
     * ground drops {@link #DROP} or more below it, or is water that far down, at the height one
     * walks at (a block above the path's surface).
     */
    public static List<Position> railings(List<Position> path, List<Lot> lots, Ground ground) {
        var onPath = new LinkedHashSet<Position>();
        path.forEach(at -> onPath.add(key(at)));
        var rails = new LinkedHashSet<Position>();
        for (var at : path) {
            for (var step : STEPS) {
                int x = at.x() + step[0];
                int z = at.z() + step[1];
                if (onPath.contains(key(x, z)) || inside(lots, x, z)) {
                    continue;
                }
                var below = ground.height(x, z);
                if (below.isEmpty()) {
                    below = ground.water(x, z);
                }
                if (below.isPresent() && at.y() - below.getAsInt() >= DROP) {
                    rails.add(new Position(x, at.y() + 1, z));
                }
            }
        }
        return List.copyOf(rails);
    }

    private static boolean isEdge(int x, int y, int z, Ground ground) {
        for (var step : STEPS) {
            int nx = x + step[0];
            int nz = z + step[1];
            var beside = ground.height(nx, nz);
            if (beside.isPresent() ? y - beside.getAsInt() >= DROP : ground.water(nx, nz).isPresent()) {
                return true;
            }
        }
        return false;
    }

    /** The columns of {@code path} over water: the bridge it needs, in walking order. */
    public static List<Position> bridges(List<Position> path, Ground ground) {
        return path.stream()
                .filter(at -> ground.height(at.x(), at.z()).isEmpty() && ground.water(at.x(), at.z()).isPresent())
                .toList();
    }

    /**
     * Cheapest walk to a way: over land only, or crossing water as bridge columns too. A state is a
     * column and the height the path runs at over it: natural ground may be graded
     * ({@link #gradable}), so one column may be walked at several heights.
     */
    private static List<Position> search(Position first, Position center, int plazaRadius, List<Lot> lots,
                                         Ground ground, boolean bridging) {
        record Open(Position at, int cost) {
        }
        Map<Position, Position> cameFrom = new LinkedHashMap<>();
        Map<Position, Integer> length = new LinkedHashMap<>();
        Map<Position, Integer> best = new LinkedHashMap<>();
        var open = new PriorityQueue<Open>(Comparator.comparingInt(Open::cost)
                .thenComparing(Open::at));
        cameFrom.put(first, first);
        length.put(first, 0);
        best.put(first, 0);
        open.add(new Open(first, 0));
        while (!open.isEmpty()) {
            var current = open.poll();
            var at = current.at();
            if (current.cost() > best.get(at)) {
                continue;
            }
            if (!at.equals(first) && reached(at, center, plazaRadius, ground)) {
                return walkBack(at, first, cameFrom);
            }
            int steps = length.get(at);
            if (steps >= MAX_LENGTH) {
                continue;
            }
            for (var step : STEPS) {
                int x = at.x() + step[0];
                int z = at.z() + step[1];
                if (inside(lots, x, z)) {
                    continue;
                }
                for (var next : nextSteps(at, x, z, ground, bridging)) {
                    var there = next.at();
                    int total = current.cost() + next.cost();
                    if (best.containsKey(there) && best.get(there) <= total) {
                        continue;
                    }
                    best.put(there, total);
                    cameFrom.put(there, at);
                    length.put(there, steps + 1);
                    open.add(new Open(there, total));
                }
            }
        }
        return List.of();
    }

    /** A step of the walk: where it lands (the column at the height walked) and what it costs. */
    private record Step(Position at, int cost) {
    }

    /** The steps from {@code at} onto the column {@code x, z}: at each height it may be walked at. */
    private static List<Step> nextSteps(Position at, int x, int z, Ground ground, boolean bridging) {
        var height = ground.height(x, z);
        if (height.isEmpty() && bridging) {
            var water = ground.water(x, z);
            if (water.isPresent() && Math.abs(water.getAsInt() - at.y()) <= 1) {
                int y = water.getAsInt();
                return List.of(new Step(new Position(x, y, z), BRIDGE_COST + (y != at.y() ? CLIMB_COST : 0)));
            }
        }
        int fell = 0;
        if (height.isEmpty()) {
            height = ground.felled(x, z);
            fell = FELL_COST;
        }
        if (height.isEmpty()) {
            return List.of();
        }
        int natural = height.getAsInt();
        var steps = new ArrayList<Step>(3);
        for (int y = at.y() - 1; y <= at.y() + 1; y++) {
            if (!gradable(x, z, natural, y, ground)) {
                continue;
            }
            int cost = 1 + fell + DIG_COST * Math.abs(y - natural);
            if (isEdge(x, y, z, ground)) {
                cost += EDGE_COST;
            }
            if (y != at.y()) {
                cost += CLIMB_COST;
            }
            steps.add(new Step(new Position(x, y, z), cost));
        }
        return steps;
    }

    /**
     * Where a door opens: the column just outside the lot next to {@code doorway} (a door block on
     * the lot's edge), or, without one, outside the middle of the lot's {@code front} side.
     */
    public static Position outside(Lot lot, Optional<Position> doorway, int frontDx, int frontDz) {
        if (doorway.isPresent()) {
            var door = doorway.get();
            int dx = door.x() == lot.origin().x() ? -1 : door.x() == lot.maxX() ? 1 : 0;
            int dz = door.z() == lot.origin().z() ? -1 : door.z() == lot.maxZ() ? 1 : 0;
            if (dx != 0 || dz != 0) {
                return new Position(door.x() + (dz == 0 ? dx : 0), door.y(), door.z() + dz);
            }
        }
        int midX = lot.origin().x() + (lot.width() - 1) / 2;
        int midZ = lot.origin().z() + (lot.depth() - 1) / 2;
        int x = frontDx > 0 ? lot.maxX() + 1 : frontDx < 0 ? lot.origin().x() - 1 : midX;
        int z = frontDz > 0 ? lot.maxZ() + 1 : frontDz < 0 ? lot.origin().z() - 1 : midZ;
        return new Position(x, lot.origin().y(), z);
    }

    private static boolean reached(Position at, Position center, int plazaRadius, Ground ground) {
        long dx = at.x() - center.x();
        long dz = at.z() - center.z();
        return dx * dx + dz * dz <= (long) plazaRadius * plazaRadius || ground.isPath(at.x(), at.z());
    }

    /** The path from {@code first} to the column before {@code reached}, the way or plaza it comes to. */
    private static List<Position> walkBack(Position reached, Position first, Map<Position, Position> cameFrom) {
        var path = new ArrayList<Position>();
        var at = cameFrom.get(reached);
        while (true) {
            path.add(at);
            if (at.equals(first)) {
                break;
            }
            at = cameFrom.get(at);
        }
        Collections.reverse(path);
        // A column has one surface: a walk crossing a column twice, at two heights, cannot be laid.
        long columns = path.stream().map(Footpaths::key).distinct().count();
        return columns == path.size() ? List.copyOf(path) : List.of();
    }

    private static boolean inside(List<Lot> lots, int x, int z) {
        return lots.stream().anyMatch(lot -> x >= lot.origin().x() && x <= lot.maxX() && z >= lot.origin().z() && z <= lot.maxZ());
    }

    private static Position key(Position at) {
        return key(at.x(), at.z());
    }

    private static Position key(int x, int z) {
        return new Position(x, 0, z);
    }
}
