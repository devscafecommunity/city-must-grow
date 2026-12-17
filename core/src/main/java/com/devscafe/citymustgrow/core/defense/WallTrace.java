package com.devscafe.citymustgrow.core.defense;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * The line a wall is drawn along: the edge of the village's shape, made of straight stretches.
 * The raw edge of the shape wobbles with every house corner; the wall follows it only to within
 * {@link #TOLERANCE} blocks, in straight lines from turn to turn, each drawn side by side (a
 * column always touches the next by a side, never only by a corner), so its top can be walked.
 */
final class WallTrace {

    /** The wall strays at most this far (in blocks) from the edge of the village's shape. */
    static final double TOLERANCE = 2.5;

    /** The eight cells round a cell, clockwise from the west (x to the east, z to the south). */
    private static final int[][] ROUND = {{-1, 0}, {-1, -1}, {0, -1}, {1, -1}, {1, 0}, {1, 1}, {0, 1}, {-1, 1}};

    private WallTrace() {
    }

    /**
     * The walls round the shape {@code inside} (cell {@code (x, z)} at {@code x + z * width}, no
     * holes): one closed line of cells for each separate part of it, each cell {@code {x, z}},
     * in the order the wall runs.
     */
    static List<List<int[]>> loops(boolean[] inside, int width, int depth) {
        var seen = new boolean[inside.length];
        var loops = new ArrayList<List<int[]>>();
        for (int z = 0; z < depth; z++) {
            for (int x = 0; x < width; x++) {
                int i = x + z * width;
                if (!inside[i] || seen[i]) {
                    continue;
                }
                mark(inside, seen, i, width, depth);
                loops.add(drawn(straightened(edge(inside, x, z, width, depth))));
            }
        }
        return loops;
    }

    /** Marks the whole part of the shape the cell {@code start} is of. */
    private static void mark(boolean[] inside, boolean[] seen, int start, int width, int depth) {
        var queue = new ArrayDeque<Integer>();
        seen[start] = true;
        queue.add(start);
        while (!queue.isEmpty()) {
            int i = queue.poll();
            int x = i % width;
            int z = i / width;
            // By sides and by corners, as the edge is followed.
            for (int side = 0; side < ROUND.length; side++) {
                int nx = x + ROUND[side][0];
                int nz = z + ROUND[side][1];
                if (nx < 0 || nz < 0 || nx >= width || nz >= depth) {
                    continue;
                }
                int n = nx + nz * width;
                if (inside[n] && !seen[n]) {
                    seen[n] = true;
                    queue.add(n);
                }
            }
        }
    }

    /**
     * The cells along the edge of the part of the shape whose first cell (by rows) is
     * {@code (startX, startZ)}, in order, going round it once (Moore's neighbour tracing).
     */
    private static List<int[]> edge(boolean[] inside, int startX, int startZ, int width, int depth) {
        var cells = new ArrayList<int[]>();
        int x = startX;
        int z = startZ;
        // The cell to the west of the first one is outside: the search round each cell starts from the last cell seen outside.
        int fromX = startX - 1;
        int fromZ = startZ;
        int firstX = 0;
        int firstZ = 0;
        int limit = 4 * inside.length + 8;
        while (cells.size() < limit) {
            int from = 0;
            for (int side = 0; side < ROUND.length; side++) {
                if (x + ROUND[side][0] == fromX && z + ROUND[side][1] == fromZ) {
                    from = side;
                }
            }
            int nextX = x;
            int nextZ = z;
            boolean moved = false;
            for (int turn = 1; turn <= ROUND.length && !moved; turn++) {
                int side = (from + turn) % ROUND.length;
                int nx = x + ROUND[side][0];
                int nz = z + ROUND[side][1];
                if (nx >= 0 && nz >= 0 && nx < width && nz < depth && inside[nx + nz * width]) {
                    nextX = nx;
                    nextZ = nz;
                    moved = true;
                } else {
                    fromX = nx;
                    fromZ = nz;
                }
            }
            if (!moved) {
                cells.add(new int[] {x, z}); // a part of one cell
                break;
            }
            if (cells.isEmpty()) {
                firstX = nextX;
                firstZ = nextZ;
            } else if (x == startX && z == startZ && nextX == firstX && nextZ == firstZ) {
                break; // round once: back at the first cell, about to leave it the same way
            }
            cells.add(new int[] {x, z});
            x = nextX;
            z = nextZ;
        }
        return cells;
    }

    /**
     * The turns of the closed line {@code cells}, the cells between two turns left out where they
     * lie within {@link #TOLERANCE} of the straight line between them (Douglas and Peucker's).
     */
    private static List<int[]> straightened(List<int[]> cells) {
        if (cells.size() < 4) {
            return cells;
        }
        // Two turns to start from: the first cell and the one farthest from it.
        int far = 0;
        long farthest = -1;
        for (int i = 1; i < cells.size(); i++) {
            long dx = cells.get(i)[0] - cells.get(0)[0];
            long dz = cells.get(i)[1] - cells.get(0)[1];
            if (dx * dx + dz * dz > farthest) {
                farthest = dx * dx + dz * dz;
                far = i;
            }
        }
        var closed = new ArrayList<>(cells);
        closed.add(cells.get(0));
        var kept = new boolean[closed.size()];
        kept[0] = true;
        kept[far] = true;
        kept[closed.size() - 1] = true;
        var spans = new ArrayDeque<int[]>();
        spans.add(new int[] {0, far});
        spans.add(new int[] {far, closed.size() - 1});
        while (!spans.isEmpty()) {
            var span = spans.poll();
            var a = closed.get(span[0]);
            var b = closed.get(span[1]);
            int worst = -1;
            double most = TOLERANCE;
            for (int i = span[0] + 1; i < span[1]; i++) {
                double off = offLine(closed.get(i), a, b);
                if (off > most) {
                    most = off;
                    worst = i;
                }
            }
            if (worst >= 0) {
                kept[worst] = true;
                spans.add(new int[] {span[0], worst});
                spans.add(new int[] {worst, span[1]});
            }
        }
        var turns = new ArrayList<int[]>();
        for (int i = 0; i < closed.size() - 1; i++) {
            if (kept[i]) {
                turns.add(closed.get(i));
            }
        }
        return turns;
    }

    /** How far the cell is from the stretch between {@code a} and {@code b}. */
    private static double offLine(int[] cell, int[] a, int[] b) {
        double dx = b[0] - a[0];
        double dz = b[1] - a[1];
        double length = dx * dx + dz * dz;
        double along = length == 0 ? 0 : Math.clamp(((cell[0] - a[0]) * dx + (cell[1] - a[1]) * dz) / length, 0, 1);
        return Math.hypot(cell[0] - (a[0] + along * dx), cell[1] - (a[1] + along * dz));
    }

    /** The closed line through {@code turns}, every cell of it, each touching the next by a side. */
    private static List<int[]> drawn(List<int[]> turns) {
        var cells = new ArrayList<int[]>();
        for (int i = 0; i < turns.size(); i++) {
            var a = turns.get(i);
            var b = turns.get((i + 1) % turns.size());
            int dx = Math.abs(b[0] - a[0]);
            int dz = Math.abs(b[1] - a[1]);
            int stepX = Integer.signum(b[0] - a[0]);
            int stepZ = Integer.signum(b[1] - a[1]);
            int x = a[0];
            int z = a[1];
            int alongX = 0;
            int alongZ = 0;
            // The last cell of a stretch is the first of the next.
            while (alongX < dx || alongZ < dz) {
                cells.add(new int[] {x, z});
                if (alongZ >= dz || (alongX < dx && (1 + 2L * alongX) * dz < (1 + 2L * alongZ) * dx)) {
                    x += stepX;
                    alongX++;
                } else {
                    z += stepZ;
                    alongZ++;
                }
            }
        }
        if (cells.isEmpty() && !turns.isEmpty()) {
            cells.add(turns.get(0));
        }
        return cells;
    }
}
