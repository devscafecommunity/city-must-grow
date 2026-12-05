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
    }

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
    private static final int[][] STEPS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private Footpaths() {
    }

    /**
     * The columns of the footpath from {@code door} (just outside the building), the door's column
     * first, to the last one before the way it joins; empty when the door already opens onto a
     * way, or when no way can be reached within {@link #MAX_LENGTH} steps.
     */
    public static List<Position> plan(Position door, Position center, int plazaRadius, List<Lot> lots, Ground ground) {
        var start = ground.height(door.x(), door.z());
        if (start.isEmpty() || inside(lots, door.x(), door.z())) {
            return List.of();
        }
        var first = new Position(door.x(), start.getAsInt(), door.z());
        if (reached(first, center, plazaRadius, ground)) {
            return List.of();
        }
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

    /** Cheapest walk to a way: over land only, or crossing water as bridge columns too. */
    private static List<Position> search(Position first, Position center, int plazaRadius, List<Lot> lots,
                                         Ground ground, boolean bridging) {
        record Open(Position at, int cost) {
        }
        Map<Position, Position> cameFrom = new LinkedHashMap<>();
        Map<Position, Integer> length = new LinkedHashMap<>();
        Map<Position, Integer> best = new LinkedHashMap<>();
        var open = new PriorityQueue<Open>(Comparator.comparingInt(Open::cost)
                .thenComparing(Open::at));
        cameFrom.put(key(first), first);
        length.put(key(first), 0);
        best.put(key(first), 0);
        open.add(new Open(first, 0));
        while (!open.isEmpty()) {
            var current = open.poll();
            var at = current.at();
            if (current.cost() > best.get(key(at))) {
                continue;
            }
            if (!at.equals(first) && reached(at, center, plazaRadius, ground)) {
                return walkBack(cameFrom.get(key(at)), first, cameFrom);
            }
            int steps = length.get(key(at));
            if (steps >= MAX_LENGTH) {
                continue;
            }
            for (var step : STEPS) {
                int x = at.x() + step[0];
                int z = at.z() + step[1];
                var next = key(x, z);
                if (inside(lots, x, z)) {
                    continue;
                }
                var height = ground.height(x, z);
                int cost = 1;
                if (height.isEmpty() && bridging) {
                    height = ground.water(x, z);
                    cost = BRIDGE_COST;
                } else if (height.isPresent() && isEdge(x, height.getAsInt(), z, ground)) {
                    cost += EDGE_COST;
                }
                if (height.isEmpty() || Math.abs(height.getAsInt() - at.y()) > 1) {
                    continue;
                }
                if (height.getAsInt() != at.y()) {
                    cost += CLIMB_COST;
                }
                int total = current.cost() + cost;
                if (best.containsKey(next) && best.get(next) <= total) {
                    continue;
                }
                var there = new Position(x, height.getAsInt(), z);
                best.put(next, total);
                cameFrom.put(next, at);
                length.put(next, steps + 1);
                open.add(new Open(there, total));
            }
        }
        return List.of();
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

    private static List<Position> walkBack(Position last, Position first, Map<Position, Position> cameFrom) {
        var path = new ArrayList<Position>();
        var at = last;
        while (true) {
            path.add(at);
            if (at.x() == first.x() && at.z() == first.z()) {
                break;
            }
            at = cameFrom.get(key(at));
        }
        Collections.reverse(path);
        return List.copyOf(path);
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
