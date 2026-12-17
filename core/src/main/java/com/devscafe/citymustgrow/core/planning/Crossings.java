package com.devscafe.citymustgrow.core.planning;

import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * Where water parts the village's ways, a crossing joins them: a village (a vanilla one, most
 * often) whose paths come down to a river on both banks gets a bridge where the two come closest
 * (playtest: the paths stopped at the river, one on each bank). Each building's footpath only
 * bridges water that cuts it off from every way ({@link Footpaths}); this joins the ways
 * themselves, so the village is one.
 *
 * <p>The ways within {@code reach} of the center are cut into pieces (columns of way touching, side
 * by side or by a corner); a piece smaller than {@link #MIN_WAY} is no way (a patch of gravel on a
 * shore). From the largest piece, the cheapest walk to another piece is found, with the step rules
 * of footpaths (a column of bridge costs {@link Footpaths#BRIDGE_COST} steps; climbing at most a
 * block a step); that piece joins, and so on; when none is within a walk, the largest piece left
 * starts again on its own (a piece far off is not the village's). A walk that crosses water, at most
 * {@link Footpaths#MAX_SPAN} columns of it, is a crossing: its columns over water are the bridge.
 * A walk over land only asks for nothing here. Pure: the world is read through {@link Footpaths.Ground}.
 */
public final class Crossings {

    /** A piece of way with fewer columns than this is no way. */
    public static final int MIN_WAY = 8;
    /** The longest walk looked for between two pieces of way, in steps. */
    static final int MOST_COST = 64;
    /** The most crossings planned at once. */
    public static final int MOST = 4;
    /** Only the largest pieces of way are joined: a walk is looked for from each, so their number is the cost. */
    static final int MOST_PIECES = 12;
    private static final int[][] STEPS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final int[][] TOUCHING = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    private Crossings() {
    }

    /**
     * The crossings the village's ways need: each the walk from one piece of way to another, its
     * first column next to the piece it leaves and its last next to the one it reaches, through
     * water somewhere. The bridge of each is {@link Footpaths#bridges}.
     */
    public static List<List<Position>> plan(Position center, int reach, List<Lot> lots, Footpaths.Ground ground) {
        var map = new Terrain(center, reach, lots, ground);
        var pieces = map.pieces();
        if (pieces.size() > MOST_PIECES) {
            pieces = pieces.subList(0, MOST_PIECES);
        }
        if (pieces.size() < 2) {
            return List.of();
        }
        Map<Long, Integer> pieceOf = new LinkedHashMap<>();
        for (int i = 0; i < pieces.size(); i++) {
            for (long column : pieces.get(i)) {
                pieceOf.put(column, i);
            }
        }
        var joined = new LinkedHashSet<>(pieces.getFirst());
        Set<Integer> left = new LinkedHashSet<>();
        for (int i = 1; i < pieces.size(); i++) {
            left.add(i);
        }
        var crossings = new ArrayList<List<Position>>();
        while (!left.isEmpty() && crossings.size() < MOST) {
            var walk = map.walk(joined, column -> {
                var piece = pieceOf.get(column);
                return piece != null && left.contains(piece);
            });
            if (walk.isEmpty()) {
                // Nothing within a walk of these: the largest piece left is looked at on its own.
                int next = left.iterator().next();
                left.remove(next);
                joined = new LinkedHashSet<>(pieces.get(next));
                continue;
            }
            var route = walk.get();
            int reached = pieceOf.get(key(route.end().x(), route.end().z()));
            left.remove(reached);
            joined.addAll(pieces.get(reached));
            var bridge = Footpaths.bridges(route.columns(), ground);
            if (!bridge.isEmpty() && bridge.size() <= Footpaths.MAX_SPAN) {
                crossings.add(route.columns());
            }
        }
        return List.copyOf(crossings);
    }

    private record Route(List<Position> columns, Position end) {
    }

    /** The ground within reach, read once a column. */
    private static final class Terrain {

        private final Position center;
        private final int reach;
        private final List<Lot> lots;
        private final Footpaths.Ground ground;
        private final Map<Long, OptionalInt> heights = new LinkedHashMap<>();
        private final Map<Long, OptionalInt> waters = new LinkedHashMap<>();

        Terrain(Position center, int reach, List<Lot> lots, Footpaths.Ground ground) {
            this.center = center;
            this.reach = reach;
            this.lots = lots;
            this.ground = ground;
        }

        boolean within(int x, int z) {
            long dx = x - center.x();
            long dz = z - center.z();
            return dx * dx + dz * dz <= (long) reach * reach;
        }

        OptionalInt height(int x, int z) {
            return heights.computeIfAbsent(key(x, z), column -> ground.height(x, z));
        }

        OptionalInt water(int x, int z) {
            return waters.computeIfAbsent(key(x, z), column -> ground.water(x, z));
        }

        /** The pieces of way within reach, the largest first (then the one with the lowest column). */
        List<List<Long>> pieces() {
            Set<Long> ways = new LinkedHashSet<>();
            for (int x = center.x() - reach; x <= center.x() + reach; x++) {
                for (int z = center.z() - reach; z <= center.z() + reach; z++) {
                    if (within(x, z) && ground.isPath(x, z) && height(x, z).isPresent()) {
                        ways.add(key(x, z));
                    }
                }
            }
            var pieces = new ArrayList<List<Long>>();
            Set<Long> seen = new LinkedHashSet<>();
            for (long start : ways) {
                if (!seen.add(start)) {
                    continue;
                }
                var piece = new ArrayList<Long>();
                var queue = new ArrayDeque<Long>();
                queue.add(start);
                while (!queue.isEmpty()) {
                    long column = queue.poll();
                    piece.add(column);
                    for (var step : TOUCHING) {
                        long next = key(x(column) + step[0], z(column) + step[1]);
                        if (ways.contains(next) && seen.add(next)) {
                            queue.add(next);
                        }
                    }
                }
                if (piece.size() >= MIN_WAY) {
                    Collections.sort(piece);
                    pieces.add(List.copyOf(piece));
                }
            }
            pieces.sort(Comparator.comparingInt((List<Long> piece) -> -piece.size()).thenComparing(piece -> piece.getFirst()));
            return pieces;
        }

        /** The cheapest walk from any column of {@code from} to a column {@code goal} accepts, over land or water. */
        java.util.Optional<Route> walk(Set<Long> from, java.util.function.LongPredicate goal) {
            record Open(long column, int y, int cost) {
            }
            Map<Long, Long> cameFrom = new LinkedHashMap<>();
            Map<Long, Integer> best = new LinkedHashMap<>();
            Map<Long, Integer> ys = new LinkedHashMap<>();
            var open = new PriorityQueue<Open>(Comparator.comparingInt(Open::cost).thenComparingLong(Open::column));
            for (long column : from) {
                var y = height(x(column), z(column));
                if (y.isPresent()) {
                    best.put(column, 0);
                    ys.put(column, y.getAsInt());
                    open.add(new Open(column, y.getAsInt(), 0));
                }
            }
            while (!open.isEmpty()) {
                var current = open.poll();
                if (current.cost() > best.get(current.column())) {
                    continue;
                }
                if (!from.contains(current.column()) && goal.test(current.column())) {
                    return java.util.Optional.of(route(current.column(), from, cameFrom, ys));
                }
                for (var step : STEPS) {
                    int x = x(current.column()) + step[0];
                    int z = z(current.column()) + step[1];
                    long next = key(x, z);
                    if (!within(x, z) || from.contains(next) || inside(x, z)) {
                        continue;
                    }
                    var height = height(x, z);
                    int cost = 1;
                    if (height.isEmpty()) {
                        height = water(x, z);
                        cost = Footpaths.BRIDGE_COST;
                    }
                    if (height.isEmpty() || Math.abs(height.getAsInt() - current.y()) > 1) {
                        continue;
                    }
                    if (height.getAsInt() != current.y()) {
                        cost += Footpaths.CLIMB_COST;
                    }
                    int total = current.cost() + cost;
                    if (total > MOST_COST || best.containsKey(next) && best.get(next) <= total) {
                        continue;
                    }
                    best.put(next, total);
                    ys.put(next, height.getAsInt());
                    cameFrom.put(next, current.column());
                    open.add(new Open(next, height.getAsInt(), total));
                }
            }
            return java.util.Optional.empty();
        }

        /** The walk's columns, from the first off {@code from} to the one before {@code end}; {@code end} apart. */
        private Route route(long end, Set<Long> from, Map<Long, Long> cameFrom, Map<Long, Integer> ys) {
            var columns = new ArrayList<Position>();
            Long at = cameFrom.get(end);
            while (at != null && !from.contains(at)) {
                columns.add(new Position(x(at), ys.get(at), z(at)));
                at = cameFrom.get(at);
            }
            Collections.reverse(columns);
            return new Route(List.copyOf(columns), new Position(x(end), ys.get(end), z(end)));
        }

        private boolean inside(int x, int z) {
            return lots.stream().anyMatch(lot -> x >= lot.origin().x() && x <= lot.maxX() && z >= lot.origin().z() && z <= lot.maxZ());
        }
    }

    static long key(int x, int z) {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }

    static int x(long key) {
        return (int) (key >> 32);
    }

    static int z(long key) {
        return (int) key;
    }
}
