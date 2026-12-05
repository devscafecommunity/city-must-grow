package com.devscafe.citymustgrow.core.planning;

import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * The footpath from a building's door to the village's ways: the shortest walk over open ground
 * to the nearest path (a road, a lane, another footpath) or to the plaza around the center. It
 * goes round every lot (never through a house or a field) and climbs at most one block per step.
 * A house nobody can walk to is a trap for its villagers at night (third playtest), so every
 * finished building gets one. Pure: the world is read through {@link Ground}.
 */
public final class Footpaths {

    /** The ground the path walks on, column by column. */
    public interface Ground {

        /** The height of the walking surface at the column, empty where nobody walks (water, lava, a wall). */
        OptionalInt height(int x, int z);

        /** Whether the column is already a way (a path block, a road): the footpath joins it there. */
        boolean isPath(int x, int z);
    }

    /** The farthest a footpath reaches, in steps: past that the building waits for the roads to come. */
    public static final int MAX_LENGTH = 48;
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
        Map<Position, Position> cameFrom = new HashMap<>();
        Map<Position, Integer> length = new HashMap<>();
        var open = new ArrayDeque<Position>();
        cameFrom.put(key(first), first);
        length.put(key(first), 0);
        open.add(first);
        while (!open.isEmpty()) {
            var at = open.poll();
            int steps = length.get(key(at));
            if (steps >= MAX_LENGTH) {
                continue;
            }
            for (var step : STEPS) {
                int x = at.x() + step[0];
                int z = at.z() + step[1];
                var next = key(x, z);
                if (cameFrom.containsKey(next) || inside(lots, x, z)) {
                    continue;
                }
                var height = ground.height(x, z);
                if (height.isEmpty() || Math.abs(height.getAsInt() - at.y()) > 1) {
                    continue;
                }
                var there = new Position(x, height.getAsInt(), z);
                cameFrom.put(next, at);
                if (reached(there, center, plazaRadius, ground)) {
                    return walkBack(at, first, cameFrom);
                }
                length.put(next, steps + 1);
                open.add(there);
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
