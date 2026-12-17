package com.devscafe.citymustgrow.core.defense;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BiPredicate;
import java.util.function.ToIntBiFunction;

/**
 * What of a village's ring is worth building, and how: the wall is raised only where it can stand
 * and where it shuts something out.
 *
 * <ul>
 * <li>Water is not walled: a village on a shore has its wall on the land side only, from water to
 * water. A scrap of land the ring crosses between two waters (a sand spit, an islet: fewer than
 * {@link #MIN_RUN} columns) is left alone too.
 * <li>A wall of whole blocks ({@link Walls.Style#walkable}) is a walk: each column's top is at
 * most a block below the next one's, so a column down a slope is raised (by {@link #MAX_RAISE} at
 * most: at a cliff the walk breaks, and the cliff is the wall). A palisade is only raised to stand
 * as high as its neighbour up a step.
 * <li>Each stretch of a wall of whole blocks long enough to be worth a walk has stairs up to it:
 * by one end, or by both if it is long ({@link #stairs}).
 * <li>Where a tower or a gatehouse stands across the ring ({@link Ground#TOWER}), the ring's
 * columns are its own: the plan leaves them to it, and the stretches either side end against it.
 * </ul>
 */
public final class WallPlan {

    /** What the ring finds where a column would stand. */
    public enum Ground {
        /** Firm natural ground: a column can stand here. */
        LAND,
        /** Water: nothing is built. */
        WATER,
        /** A way crosses the ring, or a gateway is left: open. */
        WAY,
        /** Something stands here for now (a tree, a roof): no column until it is gone. */
        BLOCKED,
        /** The world is not loaded here. */
        UNKNOWN,
        /**
         * A tower or a gatehouse of the wall stands across the ring here, or is being raised: it
         * builds this column itself (its stub of wall, its shaft, its passage), so the plan does not.
         */
        TOWER
    }

    /** A column of the ring: {@code floor} is the y of the first free block on its ground. */
    public record Column(int floor, Ground ground) {
    }

    /**
     * Stairs up to the wall: steps going in from the wall's column {@code wall}, one cell further
     * for each block down, {@code (dx, dz)} the way in.
     */
    public record Stair(Position wall, int dx, int dz, int steps) {

        /** The cell of the {@code step}-th step (1 by the wall), y 0. */
        public Position cell(int step) {
            return new Position(wall.x() + dx * step, 0, wall.z() + dz * step);
        }

        public List<Position> cells() {
            var cells = new ArrayList<Position>();
            for (int step = 1; step <= steps; step++) {
                cells.add(cell(step));
            }
            return cells;
        }
    }

    /**
     * A piece of the battlements hung on the wall's outer side, in the cell {@code cell} (y 0) just
     * outside a column of a walked wall: a corbel level with the wall's last block, under the
     * parapet, level with the walk, and on every other cell a merlon over that ({@code merlon}),
     * so an archer on the walk stands behind a parapet and shoots through the crenels. The corbel
     * is a stair turned upside down, its back against the wall ({@code (dx, dz)}, the way to the
     * wall); at an outer corner ({@code corner}), where the cell only touches the wall by a corner,
     * it is a whole block. {@code top} is the walk's y.
     */
    public record Battlement(Position cell, int dx, int dz, int top, boolean merlon, boolean corner) {

        public Battlement {
            cell = new Position(cell.x(), 0, cell.z());
        }

        /** The y of the corbel, its lowest block: level with the wall's last block. */
        public int bottom() {
            return top - 1;
        }

        /** How many blocks it is: the corbel and the parapet, and the merlon if it has one. */
        public int blocks() {
            return merlon ? 3 : 2;
        }
    }

    /** A stretch of land between waters shorter than this is not worth a wall. */
    public static final int MIN_RUN = 12;
    /** A column of a walked wall is raised at most this much to keep the walk whole down a slope. */
    public static final int MAX_RAISE = 3;
    /** A palisade's column is raised at most this much to stand as high as its neighbour up a step. */
    public static final int MAX_STEP = 2;
    /** A stretch shorter than this has no stairs: there is no walk to speak of. */
    public static final int MIN_WALK = 8;
    /** A stretch at least this long has stairs by both its ends. */
    public static final int LONG_WALK = 32;
    /** Stairs are looked for at most this many columns along the wall from its end. */
    static final int STAIR_SEARCH = 24;
    /** A step's ground may be this much higher or lower than the wall's. */
    static final int STAIR_GROUND = 1;

    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private final Walls.Style style;
    private final Map<Position, Column> ring;
    /** The y of the first free block above each column to build. */
    private final Map<Position, Integer> tops;
    /** The stretches of wall, each a run of columns to build side by side, in a steady order. */
    private final List<List<Position>> stretches;
    private final boolean wet;
    private final boolean known;

    private WallPlan(Walls.Style style, Map<Position, Column> ring, Map<Position, Integer> tops,
                     List<List<Position>> stretches, boolean wet, boolean known) {
        this.style = style;
        this.ring = ring;
        this.tops = tops;
        this.stretches = stretches;
        this.wet = wet;
        this.known = known;
    }

    /**
     * The plan for the whole ring {@code ring} (every column, y 0, with what is found there;
     * gateways as {@link Ground#WAY}) in the style of the village's level.
     */
    public static WallPlan of(Map<Position, Column> ring, Walls.Style style) {
        var columns = new TreeMap<>(ring);
        boolean wet = columns.values().stream().anyMatch(column -> column.ground() == Ground.WATER);
        boolean known = columns.values().stream().noneMatch(column -> column.ground() == Ground.UNKNOWN);
        var build = new LinkedHashSet<Position>();
        var seen = new LinkedHashSet<Position>();
        for (var start : columns.keySet()) {
            if (columns.get(start).ground() == Ground.WATER || !seen.add(start)) {
                continue;
            }
            // A run of the ring out of the water, gateways and all.
            var run = new ArrayList<Position>();
            var queue = new ArrayDeque<Position>();
            queue.add(start);
            while (!queue.isEmpty()) {
                var at = queue.poll();
                run.add(at);
                for (var side : SIDES) {
                    var next = new Position(at.x() + side[0], 0, at.z() + side[1]);
                    var found = columns.get(next);
                    if (found != null && found.ground() != Ground.WATER && seen.add(next)) {
                        queue.add(next);
                    }
                }
            }
            long firm = run.stream().filter(at -> columns.get(at).ground() == Ground.LAND
                    || columns.get(at).ground() == Ground.BLOCKED || columns.get(at).ground() == Ground.TOWER).count();
            boolean unsure = run.stream().anyMatch(at -> columns.get(at).ground() == Ground.UNKNOWN);
            if (!wet || firm >= MIN_RUN || unsure) {
                run.stream().filter(at -> columns.get(at).ground() == Ground.LAND).forEach(build::add);
            }
        }
        return new WallPlan(style, Map.copyOf(columns), tops(columns, build, style), stretches(build), wet, known);
    }

    private static Map<Position, Integer> tops(Map<Position, Column> columns, Set<Position> build, Walls.Style style) {
        var tops = new LinkedHashMap<Position, Integer>();
        build.stream().sorted().forEach(at -> tops.put(at, columns.get(at).floor() + style.height()));
        if (!style.walkable()) {
            // A palisade stands as high as its neighbour up a step, no more: nothing is walked.
            var raised = new LinkedHashMap<Position, Integer>();
            tops.forEach((at, top) -> {
                int most = top;
                for (var side : SIDES) {
                    most = Math.max(most, tops.getOrDefault(new Position(at.x() + side[0], 0, at.z() + side[1]), top));
                }
                raised.put(at, Math.min(top + MAX_STEP, most));
            });
            return Map.copyOf(raised);
        }
        var queue = new ArrayDeque<>(tops.keySet());
        while (!queue.isEmpty()) {
            var at = queue.poll();
            int top = tops.get(at);
            for (var side : SIDES) {
                var next = new Position(at.x() + side[0], 0, at.z() + side[1]);
                var other = tops.get(next);
                if (other == null || other >= top - 1) {
                    continue;
                }
                int raised = Math.min(columns.get(next).floor() + style.height() + MAX_RAISE, top - 1);
                if (raised > other) {
                    tops.put(next, raised);
                    queue.add(next);
                }
            }
        }
        return Map.copyOf(tops);
    }

    private static List<List<Position>> stretches(Set<Position> build) {
        var stretches = new ArrayList<List<Position>>();
        var seen = new LinkedHashSet<Position>();
        for (var start : build.stream().sorted().toList()) {
            if (!seen.add(start)) {
                continue;
            }
            var stretch = new ArrayList<Position>();
            var queue = new ArrayDeque<Position>();
            queue.add(start);
            while (!queue.isEmpty()) {
                var at = queue.poll();
                stretch.add(at);
                for (var side : SIDES) {
                    var next = new Position(at.x() + side[0], 0, at.z() + side[1]);
                    if (build.contains(next) && seen.add(next)) {
                        queue.add(next);
                    }
                }
            }
            stretches.add(List.copyOf(stretch));
        }
        return List.copyOf(stretches);
    }

    public Walls.Style style() {
        return style;
    }

    /** The columns to build (y 0). */
    public Set<Position> columns() {
        return tops.keySet();
    }

    /** The y of the first free block above the wall at {@code column}; empty where no wall is built. */
    public OptionalInt top(Position column) {
        var top = tops.get(column);
        return top == null ? OptionalInt.empty() : OptionalInt.of(top);
    }

    /** What the ring found at {@code column}; empty if the ring does not run there. */
    public java.util.Optional<Column> found(Position column) {
        return java.util.Optional.ofNullable(ring.get(column));
    }

    /** The stretches of wall: each a run of columns side by side, apart from the others (a gate, water). */
    public List<List<Position>> stretches() {
        return stretches;
    }

    /**
     * Whether there is nothing to build because nothing needs a wall: the whole ring was seen, and
     * what of it is not open is water (a village on an island).
     */
    public boolean shutByNature() {
        return tops.isEmpty() && wet && known;
    }

    /** How many columns of the ring are water, left open. */
    public int waterColumns() {
        return (int) ring.values().stream().filter(column -> column.ground() == Ground.WATER).count();
    }

    /**
     * The stairs up to a wall of whole blocks: for each stretch of {@link #MIN_WALK} columns or
     * more, by its end (where it meets a gateway, water, or just stops; by both ends from
     * {@link #LONG_WALK} columns on), the nearest column from which steps can go straight in: a
     * cell for each block of the wall's height, all {@code inside} the ring, none another flight's,
     * and with ground to stand on ({@code floorAt} gives a cell's floor, or
     * {@link Integer#MIN_VALUE} where nothing can be built) about level with the wall's. A stretch
     * with no end (a ring with no gate) has one by its first column. None for a palisade.
     */
    /**
     * The battlements of a walked wall (none for a palisade): a {@link Battlement} in each cell
     * outside the ring ({@code inside} false, not a column of the ring) beside a column to build,
     * hung at the highest walk it touches; and in each cell outside an outer corner of the wall,
     * where the battlements either side would leave a notch. A merlon on every other cell. In the
     * order of the cells.
     */
    public List<Battlement> battlements(BiPredicate<Integer, Integer> inside) {
        if (!style.walkable()) {
            return List.of();
        }
        var sides = new TreeMap<Position, int[]>();
        var top = new TreeMap<Position, Integer>();
        for (var column : new TreeMap<>(tops).keySet()) {
            for (var side : SIDES) {
                var cell = new Position(column.x() + side[0], 0, column.z() + side[1]);
                if (ring.containsKey(cell) || inside.test(cell.x(), cell.z())) {
                    continue;
                }
                sides.putIfAbsent(cell, new int[] {-side[0], -side[1]});
                top.merge(cell, tops.get(column), Math::max);
            }
        }
        var corners = new TreeMap<Position, Integer>();
        for (var column : new TreeMap<>(tops).keySet()) {
            for (int dx : new int[] {-1, 1}) {
                for (int dz : new int[] {-1, 1}) {
                    var cell = new Position(column.x() + dx, 0, column.z() + dz);
                    var oneSide = new Position(column.x() + dx, 0, column.z());
                    var otherSide = new Position(column.x(), 0, column.z() + dz);
                    if (ring.containsKey(cell) || inside.test(cell.x(), cell.z()) || sides.containsKey(cell)
                            || !sides.containsKey(oneSide) || !sides.containsKey(otherSide)) {
                        continue;
                    }
                    corners.merge(cell, tops.get(column), Math::max);
                }
            }
        }
        var battlements = new ArrayList<Battlement>();
        sides.forEach((cell, way) -> battlements.add(new Battlement(cell, way[0], way[1], top.get(cell), merlon(cell), false)));
        corners.forEach((cell, walk) -> battlements.add(new Battlement(cell, 0, 0, walk, true, true)));
        battlements.sort(Comparator.comparing(Battlement::cell));
        return List.copyOf(battlements);
    }

    /** Every other cell of the battlements has a merlon: along a straight wall they alternate. */
    private static boolean merlon(Position cell) {
        return Math.floorMod(cell.x() + cell.z(), 2) == 0;
    }

    public List<Stair> stairs(BiPredicate<Integer, Integer> inside, ToIntBiFunction<Integer, Integer> floorAt) {
        if (!style.walkable()) {
            return List.of();
        }
        var stairs = new ArrayList<Stair>();
        var stepped = new LinkedHashSet<Position>();
        for (var stretch : stretches) {
            if (stretch.size() < MIN_WALK) {
                continue;
            }
            var members = Set.copyOf(stretch);
            var ends = stretch.stream().filter(at -> neighbours(at, members) < 2).sorted().toList();
            var from = ends.isEmpty() ? List.of(stretch.getFirst()) : ends;
            int flights = stretch.size() < LONG_WALK ? 1 : 2;
            var taken = new LinkedHashSet<Position>();
            for (var end : from.stream().limit(flights).toList()) {
                stairFrom(end, members, inside, floorAt, stepped)
                        .filter(stair -> taken.add(stair.wall()))
                        .ifPresent(stair -> {
                            stairs.add(stair);
                            stepped.addAll(stair.cells());
                        });
            }
        }
        return List.copyOf(stairs);
    }

    private static long neighbours(Position at, Collection<Position> members) {
        long count = 0;
        for (var side : SIDES) {
            if (members.contains(new Position(at.x() + side[0], 0, at.z() + side[1]))) {
                count++;
            }
        }
        return count;
    }

    /** The first column along the stretch from {@code end} that stairs can go in from. */
    private java.util.Optional<Stair> stairFrom(Position end, Set<Position> stretch, BiPredicate<Integer, Integer> inside,
                                                ToIntBiFunction<Integer, Integer> floorAt, Set<Position> stepped) {
        var seen = new LinkedHashSet<Position>();
        var queue = new ArrayDeque<Position>();
        queue.add(end);
        seen.add(end);
        while (!queue.isEmpty() && seen.size() <= STAIR_SEARCH) {
            var at = queue.poll();
            var stair = stairAt(at, inside, floorAt, stepped);
            if (stair.isPresent()) {
                return stair;
            }
            for (var side : SIDES) {
                var next = new Position(at.x() + side[0], 0, at.z() + side[1]);
                if (stretch.contains(next) && seen.add(next)) {
                    queue.add(next);
                }
            }
        }
        return java.util.Optional.empty();
    }

    private java.util.Optional<Stair> stairAt(Position wall, BiPredicate<Integer, Integer> inside,
                                              ToIntBiFunction<Integer, Integer> floorAt, Set<Position> stepped) {
        int floor = ring.get(wall).floor();
        int steps = tops.get(wall) - floor;
        return java.util.Arrays.stream(SIDES)
                .sorted(Comparator.<int[]>comparingInt(side -> side[0]).thenComparingInt(side -> side[1]))
                .map(side -> new Stair(wall, side[0], side[1], steps))
                .filter(stair -> stair.cells().stream().allMatch(cell -> {
                    if (!inside.test(cell.x(), cell.z()) || ring.containsKey(cell) || stepped.contains(cell)) {
                        return false;
                    }
                    int ground = floorAt.applyAsInt(cell.x(), cell.z());
                    return ground != Integer.MIN_VALUE && Math.abs(ground - floor) <= STAIR_GROUND;
                }))
                .findFirst();
    }
}
