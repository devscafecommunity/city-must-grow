package com.devscafe.citymustgrow.core.structure;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * The air a structure closes in: every cell air reaches from the cell inside one of its doors
 * without going through a wall, a roof, a floor or a door to the outside, upstairs included (a door
 * between two rooms lets it through). What stands out of
 * doors on its lot (the path, the posts, the bushes, the corners a wing makes with the body) is not
 * in it, even under the eaves.
 *
 * <p>The game looks here for where to put what belongs inside (a hall's bell and workstations),
 * where a search of the lot's blocks would take an outside corner for the tidiest spot. A
 * structure that lets the weather in ({@link VoxelValidator}) is not drawn, so the fill never
 * reaches its edge.
 */
public final class Indoors {

    private static final int[][] SIX = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    /** A cell of the structure, in its own coordinates (those of its anchors and its blueprint). */
    public record Cell(int x, int y, int z) {
    }

    private Indoors() {
    }

    /** The cells closed in behind the plan's doors, in the order air reaches them from the first door. */
    public static Set<Cell> of(StructurePlan plan) {
        var grid = plan.grid();
        var inside = new LinkedHashSet<Cell>();
        var queue = new ArrayDeque<Cell>();
        for (var door : plan.anchors(Anchor.Kind.ENTRANCE)) {
            var first = new Cell(door.x() - door.facing().dx(), door.y(), door.z() - door.facing().dz());
            if (grid.holds(first.x(), first.y(), first.z()) && VoxelValidator.airy(grid, first.x(), first.y(), first.z())
                    && inside.add(first)) {
                queue.add(first);
            }
        }
        while (!queue.isEmpty()) {
            var cell = queue.poll();
            for (var step : SIX) {
                var next = new Cell(cell.x() + step[0], cell.y() + step[1], cell.z() + step[2]);
                if (grid.holds(next.x(), next.y(), next.z()) && passes(grid, next.x(), next.y(), next.z())
                        && inside.add(next)) {
                    queue.add(next);
                }
            }
        }
        return Collections.unmodifiableSet(inside);
    }

    /** Air goes on through a door between two rooms: what is behind it is indoors as well. */
    private static boolean passes(Grid grid, int x, int y, int z) {
        var role = grid.role(x, y, z);
        return VoxelValidator.airy(grid, x, y, z) || role == Role.INNER_DOOR_LOWER || role == Role.INNER_DOOR_UPPER;
    }
}
