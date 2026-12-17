package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;
import java.util.TreeMap;

/**
 * Dresses a road: from its centreline, column by column with the height of the land there, it
 * works out the blocks of the way, of its edges and of its lamps, in the roles of a
 * {@link RoadGrade}. Pure and deterministic: the same centreline and {@link Settings} give the same
 * cells, and a column's wear (a track's ragged edge) hangs on its position and the seed alone, so
 * a road made longer keeps the edges it had.
 *
 * <p>The road's cells are the columns near the centreline, smoothed over a few columns so the
 * steps of a line drawn on the grid do not show in its edges: those within half the width are the
 * way, the next bands out its edging ({@link RoadGrade#bands()}). Each cell belongs to the
 * centreline column it is nearest to and takes that column's land as its own.
 *
 * <p>The way is laid in half blocks: a slab where it rises, so a cart never meets a whole block's
 * step. Its surface, counted in half blocks, changes by at most one between any two cells side by
 * side, which is a block up for every two along: steeper land is cut and made up, half and half,
 * the cut cleared and the fill left to the land under the way ({@link Role#GROUND}). Over every cell
 * the road is kept free to {@link Settings#headroom()} blocks.
 *
 * <p>Water is never laid on: its stretches come back as {@link RoadDressing.Bridge}s for a bridge to
 * be built there, and land not surveyed as stretches left to dress later.
 */
public final class RoadDresser {

    /** Blocks kept free over the way, by default: a rider and a cart pass under. */
    public static final int HEADROOM = 4;
    public static final int MAX_WIDTH = 9;
    /** How tall a lamp's post is, under its lantern. */
    static final int POST = 2;
    /** The centreline is smoothed over this many columns each way before the edges are drawn. */
    static final int SMOOTHING = 2;
    /** One cell of a track's edge in this many is worn down to the path. */
    static final int WEAR_IN = 3;

    private static final double EPSILON = 1e-9;
    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    /**
     * What to dress a road as.
     *
     * @param width     the way's width, edging not counted: odd, so it has a middle (3, 5, 7)
     * @param grade     what the way and its edges are made of
     * @param lampEvery blocks along the road between two lamps; 0 for none
     * @param headroom  blocks kept free over the way
     * @param seed      the road's: it decides which cells of a track's edge are worn
     */
    public record Settings(int width, RoadGrade grade, int lampEvery, int headroom, long seed) {

        public Settings {
            if (width < 1 || width > MAX_WIDTH || width % 2 == 0) {
                throw new IllegalArgumentException("a road's width is odd, 1 to " + MAX_WIDTH + ": " + width);
            }
            if (lampEvery < 0) {
                throw new IllegalArgumentException("lamps cannot stand " + lampEvery + " apart");
            }
            if (headroom < POST + 1) {
                throw new IllegalArgumentException("headroom too low for a lamp: " + headroom);
            }
        }

        /** The grade's lamps and the default headroom. */
        public static Settings of(int width, RoadGrade grade, long seed) {
            return new Settings(width, grade, grade.lampEvery(), HEADROOM, seed);
        }

        public Settings withLampEvery(int every) {
            return new Settings(width, grade, every, headroom, seed);
        }
    }

    /** Where a cell is: x and z packed in one key, ordered as x then z. */
    private static long key(int x, int z) {
        return (long) x << 32 | (z & 0xFFFFFFFFL);
    }

    private static int keyX(long key) {
        return (int) (key >> 32);
    }

    private static int keyZ(long key) {
        return (int) key;
    }

    /**
     * A cell of the road while it is worked out. {@code band} 0 is the way, 1 the first band of
     * edging; {@code side} which side of the centreline (0 on it); {@code surface} the top of the way
     * there, in half blocks ({@code 2·y + 2} for a whole block at y).
     */
    private static final class Spot {
        final int x;
        final int z;
        final int index;
        final int side;
        final int band;
        int target;
        int low;
        int high;
        int surface;
        /** The first height free over what is laid here: where a lamp's post stands. */
        int free;

        Spot(int x, int z, int index, int side, int band) {
            this.x = x;
            this.z = z;
            this.index = index;
            this.side = side;
            this.band = band;
        }
    }

    private record Near(double distance, int index, int side) {
    }

    private record Pos(int x, int y, int z) {
    }

    private static final Comparator<Pos> ORDER = Comparator.comparingInt(Pos::y).thenComparingInt(Pos::z).thenComparingInt(Pos::x);

    private RoadDresser() {
    }

    /** The road along {@code centreline}, each column next to the one before (diagonals included). */
    public static RoadDressing dress(List<RoadColumn> centreline, Settings settings) {
        validate(centreline);
        var spots = spots(centreline, settings);
        level(spots, centreline);
        var cells = new TreeMap<Pos, Role>(ORDER);
        for (var spot : spots.values()) {
            lay(spot, centreline.get(spot.index), settings, cells);
        }
        lamps(centreline, spots, settings, cells);
        var out = new ArrayList<RoadDressing.Cell>(cells.size());
        cells.forEach((pos, role) -> out.add(new RoadDressing.Cell(pos.x(), pos.y(), pos.z(), role)));
        return new RoadDressing(out, bridges(centreline, spots), unsurveyed(centreline));
    }

    private static void validate(List<RoadColumn> centreline) {
        if (centreline.isEmpty()) {
            throw new IllegalArgumentException("a road needs a column at least");
        }
        for (int i = 1; i < centreline.size(); i++) {
            var a = centreline.get(i - 1);
            var b = centreline.get(i);
            if (Math.max(Math.abs(a.x() - b.x()), Math.abs(a.z() - b.z())) != 1) {
                throw new IllegalArgumentException("column " + i + " is not next to the one before it");
            }
        }
    }

    /** The centreline drawn smooth: each column the mean of those up to {@link #SMOOTHING} away on both sides. */
    private static double[][] smoothed(List<RoadColumn> centreline) {
        int n = centreline.size();
        var points = new double[n][2];
        for (int i = 0; i < n; i++) {
            // As far each way: the ends stay where they are.
            int reach = Math.min(SMOOTHING, Math.min(i, n - 1 - i));
            int from = i - reach;
            int to = i + reach;
            double x = 0;
            double z = 0;
            for (int j = from; j <= to; j++) {
                x += centreline.get(j).x();
                z += centreline.get(j).z();
            }
            points[i][0] = x / (to - from + 1);
            points[i][1] = z / (to - from + 1);
        }
        return points;
    }

    /**
     * The cells of the road: every column within the way's half width and its bands of the
     * smoothed centreline, each with the column it is nearest to. Columns nearest to water or to
     * land not surveyed are left out.
     */
    private static TreeMap<Long, Spot> spots(List<RoadColumn> centreline, Settings settings) {
        var line = smoothed(centreline);
        int half = settings.width() / 2;
        int bands = settings.grade().bands();
        int reach = half + bands + 1;
        var nearest = new TreeMap<Long, Near>();
        int segments = Math.max(1, centreline.size() - 1);
        for (int i = 0; i < segments; i++) {
            int a = i;
            int b = Math.min(i + 1, centreline.size() - 1);
            var from = centreline.get(a);
            var to = centreline.get(b);
            for (int x = Math.min(from.x(), to.x()) - reach; x <= Math.max(from.x(), to.x()) + reach; x++) {
                for (int z = Math.min(from.z(), to.z()) - reach; z <= Math.max(from.z(), to.z()) + reach; z++) {
                    var near = near(line[a], line[b], a, b, x, z);
                    nearest.merge(key(x, z), near, (old, now) -> now.distance() < old.distance() - EPSILON
                            || Math.abs(now.distance() - old.distance()) <= EPSILON && now.index() < old.index() ? now : old);
                }
            }
        }
        var spots = new TreeMap<Long, Spot>();
        nearest.forEach((key, near) -> {
            double out = near.distance() - (half + 0.5);
            int band = out <= EPSILON ? 0 : (int) Math.ceil(out - EPSILON);
            if (band <= bands && centreline.get(near.index()).ground() == RoadColumn.Ground.LAND) {
                spots.put(key, new Spot(keyX(key), keyZ(key), near.index(), near.side(), band));
            }
        });
        return spots;
    }

    /** How near the cell (x, z) is to the segment from {@code a} to {@code b}, and to which of its ends. */
    private static Near near(double[] a, double[] b, int ia, int ib, int x, int z) {
        double dx = b[0] - a[0];
        double dz = b[1] - a[1];
        double length = dx * dx + dz * dz;
        double t = length < EPSILON ? 0 : Math.clamp(((x - a[0]) * dx + (z - a[1]) * dz) / length, 0, 1);
        double px = a[0] + t * dx;
        double pz = a[1] + t * dz;
        double cross = dx * (z - a[1]) - dz * (x - a[0]);
        int side = Math.abs(cross) < EPSILON ? 0 : (int) Math.signum(cross);
        return new Near(Math.hypot(x - px, z - pz), t < 0.5 ? ia : ib, side);
    }

    /**
     * The surface of every cell, in half blocks: each wants the top of its column's land, and gets
     * the mean of the highest and the lowest surfaces that rise or fall at most a half block a
     * cell, which cuts and makes up the land half and half. Both bounds are reached by a search
     * from every cell at once over the road's cells side by side.
     */
    private static void level(TreeMap<Long, Spot> spots, List<RoadColumn> centreline) {
        for (var spot : spots.values()) {
            spot.target = 2 * centreline.get(spot.index).y() + 2;
            spot.low = spot.target;
            spot.high = spot.target;
        }
        spread(spots, true);
        spread(spots, false);
        for (var spot : spots.values()) {
            spot.surface = Math.floorDiv(spot.low + spot.high, 2);
        }
    }

    /** The lowest surface over every target ({@code low}) or the highest under all ({@code !low}), one half block a cell. */
    private static void spread(TreeMap<Long, Spot> spots, boolean low) {
        // Dijkstra's search from every cell at once; an entry whose value is no longer its cell's is passed over.
        record Entry(int value, long key) {
        }
        var queue = new PriorityQueue<Entry>(Comparator.comparingInt((Entry entry) -> low ? entry.value() : -entry.value())
                .thenComparingLong(Entry::key));
        spots.forEach((key, spot) -> queue.add(new Entry(low ? spot.low : spot.high, key)));
        while (!queue.isEmpty()) {
            var entry = queue.poll();
            var spot = spots.get(entry.key());
            if (entry.value() != (low ? spot.low : spot.high)) {
                continue;
            }
            for (var side : SIDES) {
                long at = key(spot.x + side[0], spot.z + side[1]);
                var next = spots.get(at);
                if (next == null) {
                    continue;
                }
                if (low && spot.low + 1 < next.low) {
                    next.low = spot.low + 1;
                    queue.add(new Entry(next.low, at));
                } else if (!low && spot.high - 1 > next.high) {
                    next.high = spot.high - 1;
                    queue.add(new Entry(next.high, at));
                }
            }
        }
    }

    /** What is laid in a cell's column: the way, a curb, a gutter or a track's edge. */
    private static void lay(Spot spot, RoadColumn column, Settings settings, TreeMap<Pos, Role> cells) {
        int s = spot.surface;
        int way = base(s);
        var grade = settings.grade();
        if (spot.band == 0) {
            // Under a track's half step the land stays: a path under a slab would only turn to dirt.
            var full = grade != RoadGrade.TRACK ? Role.PAVING : s % 2 == 0 ? Role.TRACK : Role.GROUND;
            column(spot, s, way, full, Role.MASONRY_SLAB, column.y(), settings.headroom(), cells);
            return;
        }
        switch (grade) {
            case TRACK -> {
                if (worn(settings.seed(), spot.x, spot.z)) {
                    column(spot, s, way, s % 2 == 0 ? Role.TRACK : Role.GROUND, Role.MASONRY_SLAB, column.y(),
                            settings.headroom(), cells);
                } else {
                    // The grass of the verge, at the level of the way: no step up onto it.
                    column(spot, 2 * way + 2, way, Role.GROUND, Role.GROUND, column.y(), settings.headroom(), cells);
                }
            }
            // A curb half a block over the way, wherever the way is.
            case COBBLED -> column(spot, s + 1, way, Role.MASONRY, Role.MASONRY_SLAB, column.y(), settings.headroom(), cells);
            case AVENUE -> {
                if (spot.band == 1) {
                    // The gutter, half a block under the way.
                    column(spot, s - 1, base(s - 1), Role.MASONRY, Role.MASONRY_SLAB, column.y(), settings.headroom(), cells);
                } else {
                    // The curb, level with the way and never under it: a whole block, a half higher beside a slab.
                    column(spot, s + s % 2, way, Role.DRESSED, Role.DRESSED, column.y(), settings.headroom(), cells);
                }
            }
        }
    }

    /** The height of the whole block under a surface of {@code surface} half blocks. */
    private static int base(int surface) {
        return Math.floorDiv(surface - 2, 2);
    }

    /**
     * A column whose top is {@code top} half blocks: {@code full} from {@code from} up, a slab of
     * {@code slab} on it if the top is at a half; under it the land, made up from its own top
     * {@code land}; over it the headroom, and any land standing higher, cleared.
     */
    private static void column(Spot spot, int top, int from, Role full, Role slab, int land, int headroom,
                               TreeMap<Pos, Role> cells) {
        int base = base(top);
        for (int y = Math.min(land + 1, from - 1); y < from; y++) {
            cells.put(new Pos(spot.x, y, spot.z), Role.GROUND);
        }
        for (int y = from; y <= base; y++) {
            cells.put(new Pos(spot.x, y, spot.z), full);
        }
        int free = base + 1;
        if (top % 2 != 0) {
            cells.put(new Pos(spot.x, free, spot.z), slab);
            free++;
        }
        spot.free = base + 1;
        for (int y = free; y <= Math.max(base + headroom, land); y++) {
            cells.put(new Pos(spot.x, y, spot.z), Role.CLEAR);
        }
    }

    /** Whether a cell of a track's edge is worn to the path: by its place and the seed, nothing else. */
    static boolean worn(long seed, int x, int z) {
        return SimRandom.seeded(seed).fork(key(x, z)).nextInt(WEAR_IN) == 0;
    }

    /**
     * Lamps along the road every {@link Settings#lampEvery()} blocks of its length, the first half a
     * beat in, one side then the other: a post on the outermost band, as close to the centreline's
     * column as that band comes, and a lantern on it. A column with no such cell on the side due (a
     * bridge's bank, the road's end) passes the lamp on to the next.
     */
    private static void lamps(List<RoadColumn> centreline, TreeMap<Long, Spot> spots, Settings settings,
                              TreeMap<Pos, Role> cells) {
        int every = settings.lampEvery();
        if (every == 0) {
            return;
        }
        int outer = settings.grade().bands();
        var byIndex = new TreeMap<Integer, List<Spot>>();
        spots.values().stream().filter(spot -> spot.band == outer)
                .forEach(spot -> byIndex.computeIfAbsent(spot.index, index -> new ArrayList<>()).add(spot));
        double along = 0;
        double next = every / 2.0;
        int side = 1;
        for (int i = 0; i < centreline.size(); i++) {
            var column = centreline.get(i);
            if (i > 0) {
                along += Math.hypot(column.x() - centreline.get(i - 1).x(), column.z() - centreline.get(i - 1).z());
            }
            if (along + EPSILON < next) {
                continue;
            }
            int due = side;
            var post = byIndex.getOrDefault(i, List.of()).stream()
                    .filter(spot -> spot.side == due)
                    .min(Comparator.comparingDouble((Spot spot) -> Math.hypot(spot.x - column.x(), spot.z - column.z()))
                            .thenComparingInt(spot -> spot.x).thenComparingInt(spot -> spot.z));
            if (post.isEmpty()) {
                continue;
            }
            var spot = post.get();
            for (int y = spot.free; y < spot.free + POST; y++) {
                cells.put(new Pos(spot.x, y, spot.z), settings.grade().lampPost());
            }
            cells.put(new Pos(spot.x, spot.free + POST, spot.z), Role.LANTERN);
            side = -side;
            next += every;
        }
    }

    private static List<RoadDressing.Bridge> bridges(List<RoadColumn> centreline, TreeMap<Long, Spot> spots) {
        var bridges = new ArrayList<RoadDressing.Bridge>();
        for (var run : runs(centreline, RoadColumn.Ground.WATER)) {
            int water = centreline.get(run.start()).y();
            bridges.add(new RoadDressing.Bridge(run.start(), run.end(), bank(centreline, spots, run.start() - 1, water),
                    bank(centreline, spots, run.end() + 1, water)));
        }
        return bridges;
    }

    /** The height of the block the way is laid in at the centreline's column {@code index}, or {@code water} if none is. */
    private static int bank(List<RoadColumn> centreline, TreeMap<Long, Spot> spots, int index, int water) {
        if (index < 0 || index >= centreline.size()) {
            return water;
        }
        var column = centreline.get(index);
        var spot = spots.get(key(column.x(), column.z()));
        return spot == null ? water : base(spot.surface);
    }

    private static List<RoadDressing.Stretch> unsurveyed(List<RoadColumn> centreline) {
        return runs(centreline, RoadColumn.Ground.UNKNOWN);
    }

    /** The runs of the centreline's columns on {@code ground}, in order. */
    private static List<RoadDressing.Stretch> runs(List<RoadColumn> centreline, RoadColumn.Ground ground) {
        var runs = new ArrayList<RoadDressing.Stretch>();
        int start = -1;
        for (int i = 0; i <= centreline.size(); i++) {
            boolean on = i < centreline.size() && centreline.get(i).ground() == ground;
            if (on && start < 0) {
                start = i;
            } else if (!on && start >= 0) {
                runs.add(new RoadDressing.Stretch(start, i - 1));
                start = -1;
            }
        }
        return runs;
    }
}
