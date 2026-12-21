package com.devscafe.citymustgrow.core.defense;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.kernel.Chamfer;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Stockpile;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The wall the cartographer raises round a village that has its town hall. It follows the shape
 * of the whole village ({@link #outline}): {@link #MARGIN} blocks out from every bed, workplace and
 * lot (what the guards' rounds go round), gaps between houses narrower than twice
 * {@link #CLOSING} closed, so it hugs the village rather than boxing in the town hall (fifth
 * playtest). It is open {@link #GATE_WIDTH} wide where it crosses the four cardinal lines through
 * the center (villagers cannot open gates) and wherever a way crosses it. It runs in straight
 * stretches from turn to turn ({@link WallTrace}), each column touching the next by a side. It
 * grows sturdier with the village: a palisade of logs while it is a town, then a
 * wall of cobblestone and then of stone bricks, whole blocks {@link #RAMPART} high whose top can
 * be walked ({@link WallPlan}: where it is built, how high, the stairs up to it and the battlements
 * hung on its outer side), weathered here and there ({@link #weathering}). A village
 * waits for the material of its level rather than mixing them. A village too spread out
 * ({@link #MAX_LENGTH}) is not walled.
 */
public final class Walls {

    /** The wall stands this far out from the village's beds, workplaces and lot corners. */
    public static final int MARGIN = 10;
    /** Gaps in the village narrower than twice this are walled across, not round. */
    public static final int CLOSING = 8;
    /**
     * The longest wall a village builds, in columns: one round a village grown to the limit of its
     * land ({@link com.devscafe.citymustgrow.core.village.Land#MAX_REACH}) is some 1100 long.
     */
    public static final int MAX_LENGTH = 1_600;
    /** The first wall's margin, round the lots only: its columns are taken down if the new wall leaves them inside. */
    public static final int LEGACY_MARGIN = 6;
    public static final int GATE_WIDTH = 3;
    /** The plaza around the center counts as part of the village. */
    public static final int PLAZA = 4;
    public static final int MAX_PERIMETER = 480;
    private static final int STRAIGHT = Chamfer.STRAIGHT;
    /** The cartographer builds in daylight (time of day), and goes home at dusk. */
    public static final long WORK_STARTS = 1_000;
    public static final long WORK_ENDS = 11_000;

    /** A wall of whole blocks stands this high: no mob jumps it, and an archer on it sees over the field. */
    public static final int RAMPART = 4;

    public enum Style {
        /**
         * Oak logs set upright, two high: no mob jumps them. Every other column has a stake (a
         * fence post cut from its logs) on top ({@link #stake}), so its top is ragged. A log a block.
         */
        PALISADE(2, false),
        /** Cobblestone, whole blocks, {@link #RAMPART} high: a cobblestone a block. */
        STONE(RAMPART, true),
        /** Stone bricks, whole blocks, {@link #RAMPART} high: a stone a block. */
        BRICK(RAMPART, true);

        private final int height;
        private final boolean walkable;

        Style(int height, boolean walkable) {
            this.height = height;
            this.walkable = walkable;
        }

        public int height() {
            return height;
        }

        /** Whether the wall is of whole blocks, its top a walk for the village's archers, with stairs up to it. */
        public boolean walkable() {
            return walkable;
        }
    }

    private static final List<ResourceId> LOGS = List.of("oak", "spruce", "birch", "dark_oak", "acacia", "jungle",
            "cherry", "mangrove").stream().map(wood -> ResourceId.parse(wood + "_log")).toList();
    private static final List<ResourceId> STONES = List.of(ResourceId.parse("cobblestone"));
    private static final List<ResourceId> BRICKS = List.of(ResourceId.parse("stone_bricks"), ResourceId.parse("stone"),
            ResourceId.parse("cobblestone"));

    private Walls() {
    }

    /**
     * The wall a village of this level builds: none before it is a town, a palisade as a town,
     * then whole blocks: cobblestone for a walled town, stone bricks from a city on.
     */
    public static Optional<Style> styleFor(int level) {
        if (level < VillageLevel.TOWN) {
            return Optional.empty();
        }
        if (level >= VillageLevel.CITY) {
            return Optional.of(Style.BRICK);
        }
        return Optional.of(level >= VillageLevel.WALLED_TOWN ? Style.STONE : Style.PALISADE);
    }

    public static boolean isWorkingHours(long dayTime) {
        long time = Math.floorMod(dayTime, 24_000L);
        return time >= WORK_STARTS && time < WORK_ENDS;
    }

    /**
     * The columns of the wall round the village outlined by {@code points} (its beds, workplaces
     * and lot corners), y 0 (the ground decides the height), in the order the wall runs, gateways
     * left out. The wall is closed: every column touches the next one side by side, so nothing
     * slips through at a corner. Empty if there is nothing to wall or it would be longer than
     * {@link #MAX_LENGTH}.
     */
    /** A village opens this many of its up to {@value #MAX_AXIS_GATES} cardinal gateways with no guard to spare it at all: one, by the main approach. */
    public static final int MIN_GATES = 1;
    /** The ring never opens more than this many gateways on the cardinal lines, whatever the garrison. */
    public static final int MAX_AXIS_GATES = 4;

    public static List<Position> outline(List<Position> points, Position center) {
        return outline(points, center, true, MAX_AXIS_GATES);
    }

    /**
     * As {@link #outline(List, Position)}; with {@code axisGates} false no gateway is cut on the
     * cardinal lines through the center (RP.6: a village whose ways cross the ring has its gates
     * there, where its people walk, and the wall is whole elsewhere).
     */
    public static List<Position> outline(List<Position> points, Position center, boolean axisGates) {
        return outline(points, center, axisGates, axisGates ? MAX_AXIS_GATES : 0);
    }

    /**
     * As {@link #outline(List, Position)}, but opening at most {@code maxGates} of the up to
     * {@value #MAX_AXIS_GATES} cardinal gateways (clamped to {@code 0..4}): a village short of
     * guards to watch them has fewer, narrower breaches to mind (a village with none at all still
     * gets {@link #MIN_GATES}, or nobody could ever walk in or out). Which gateways open, fewest
     * guards first: the south approach, then north, then east, then west ({@link #gatesAllowed}).
     */
    public static List<Position> outline(List<Position> points, Position center, int maxGates) {
        return outline(points, center, true, Math.clamp(maxGates, 0, MAX_AXIS_GATES));
    }

    /** How many of the wall's cardinal gateways a village with {@code guards} to watch them may open: at least {@link #MIN_GATES}. */
    public static int gatesAllowed(int guards) {
        return Math.clamp(guards, MIN_GATES, MAX_AXIS_GATES);
    }

    private static List<Position> outline(List<Position> points, Position center, boolean axisGates, int maxGates) {
        if (points.isEmpty()) {
            return List.of();
        }
        int pad = MARGIN + CLOSING + 2;
        int minX = points.stream().mapToInt(Position::x).min().orElseThrow() - pad;
        int maxX = points.stream().mapToInt(Position::x).max().orElseThrow() + pad;
        int minZ = points.stream().mapToInt(Position::z).min().orElseThrow() - pad;
        int maxZ = points.stream().mapToInt(Position::z).max().orElseThrow() + pad;
        int width = maxX - minX + 1;
        int depth = maxZ - minZ + 1;
        if ((long) width * depth > 400L * 400L) {
            return List.of();
        }
        var sources = new boolean[width * depth];
        points.forEach(point -> sources[(point.x() - minX) + (point.z() - minZ) * width] = true);
        // Closing: grow by margin + closing, then shrink by closing.
        var grown = within(Chamfer.distances(sources, width, depth), (MARGIN + CLOSING) * STRAIGHT);
        var outside = new boolean[grown.length];
        for (int i = 0; i < grown.length; i++) {
            outside[i] = !grown[i];
        }
        var fromOutside = Chamfer.distances(outside, width, depth);
        var village = new boolean[grown.length];
        for (int i = 0; i < grown.length; i++) {
            village[i] = grown[i] && fromOutside[i] > CLOSING * STRAIGHT;
        }
        var open = reachableFromBorder(village, width, depth);
        // Holes inside the village are village: the wall goes round its outer edge only.
        var inside = new boolean[open.length];
        for (int i = 0; i < open.length; i++) {
            inside[i] = !open[i];
        }
        var columns = new java.util.LinkedHashSet<Position>();
        for (var loop : WallTrace.loops(inside, width, depth)) {
            for (var cell : loop) {
                int wx = cell[0] + minX;
                int wz = cell[1] + minZ;
                boolean gate = axisGates && isGate(wx, wz, center, maxGates);
                if (!gate) {
                    columns.add(new Position(wx, 0, wz));
                }
            }
        }
        if (columns.size() > MAX_LENGTH) {
            return List.of();
        }
        return List.copyOf(columns);
    }

    /**
     * What the closed ring {@code ring} (every column of it, gateways included) holds inside: true
     * for a column {@code (x, z)} the ring goes round, false for the ring itself and all outside it.
     */
    public static java.util.function.BiPredicate<Integer, Integer> interior(java.util.Collection<Position> ring) {
        if (ring.isEmpty()) {
            return (x, z) -> false;
        }
        int minX = ring.stream().mapToInt(Position::x).min().orElseThrow() - 1;
        int maxX = ring.stream().mapToInt(Position::x).max().orElseThrow() + 1;
        int minZ = ring.stream().mapToInt(Position::z).min().orElseThrow() - 1;
        int maxZ = ring.stream().mapToInt(Position::z).max().orElseThrow() + 1;
        int width = maxX - minX + 1;
        int depth = maxZ - minZ + 1;
        var wall = new boolean[width * depth];
        ring.forEach(column -> wall[(column.x() - minX) + (column.z() - minZ) * width] = true);
        var open = reachableFromBorder(wall, width, depth);
        return (x, z) -> x >= minX && x <= maxX && z >= minZ && z <= maxZ
                && !open[(x - minX) + (z - minZ) * width] && !wall[(x - minX) + (z - minZ) * width];
    }

    private static boolean[] within(int[] distance, int limit) {
        var inside = new boolean[distance.length];
        for (int i = 0; i < distance.length; i++) {
            inside[i] = distance[i] <= limit;
        }
        return inside;
    }

    /** The cells outside the village reachable from the grid's border: holes inside count as village. */
    private static boolean[] reachableFromBorder(boolean[] village, int width, int depth) {
        var open = new boolean[village.length];
        var queue = new ArrayDeque<Integer>();
        for (int z = 0; z < depth; z++) {
            for (int x = 0; x < width; x++) {
                int i = x + z * width;
                if ((x == 0 || z == 0 || x == width - 1 || z == depth - 1) && !village[i]) {
                    open[i] = true;
                    queue.add(i);
                }
            }
        }
        while (!queue.isEmpty()) {
            int i = queue.poll();
            int x = i % width;
            int z = i / width;
            int[][] steps = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
            for (var step : steps) {
                int nx = x + step[0];
                int nz = z + step[1];
                if (nx < 0 || nz < 0 || nx >= width || nz >= depth) {
                    continue;
                }
                int n = nx + nz * width;
                if (!open[n] && !village[n]) {
                    open[n] = true;
                    queue.add(n);
                }
            }
        }
        return open;
    }

    /**
     * The first wall's ring, round the lots and the plaza only (it boxed in the town hall of a
     * generated village, whose houses are no lots): its columns are taken down where the wall
     * round the whole village leaves them inside.
     */
    public static List<Position> legacyRing(List<Lot> lots, Position center) {
        int minX = center.x() - PLAZA;
        int maxX = center.x() + PLAZA;
        int minZ = center.z() - PLAZA;
        int maxZ = center.z() + PLAZA;
        for (var lot : lots) {
            minX = Math.min(minX, lot.origin().x());
            maxX = Math.max(maxX, lot.maxX());
            minZ = Math.min(minZ, lot.origin().z());
            maxZ = Math.max(maxZ, lot.maxZ());
        }
        minX -= LEGACY_MARGIN;
        maxX += LEGACY_MARGIN;
        minZ -= LEGACY_MARGIN;
        maxZ += LEGACY_MARGIN;
        if (2L * (maxX - minX) + 2L * (maxZ - minZ) > MAX_PERIMETER) {
            return List.of();
        }
        int midX = (minX + maxX) / 2;
        int midZ = (minZ + maxZ) / 2;
        var columns = new ArrayList<Position>();
        for (int x = minX; x < maxX; x++) {
            add(columns, x, minZ, !gate(x, midX));
        }
        for (int z = minZ; z < maxZ; z++) {
            add(columns, maxX, z, !gate(z, midZ));
        }
        for (int x = maxX; x > minX; x--) {
            add(columns, x, maxZ, !gate(x, midX));
        }
        for (int z = maxZ; z > minZ; z--) {
            add(columns, minX, z, !gate(z, midZ));
        }
        return List.copyOf(columns);
    }

    /** The bill for a column of wall of the style's own height, if the stock can pay it. */
    public static Optional<Map<ResourceId, Long>> cost(Style style, Stockpile stock) {
        return cost(style, stock, style.height());
    }

    /**
     * The bill for {@code blocks} blocks of wall, if the stock can pay it: one item a block, of the
     * style's materials in their order, a kind used up before the next is touched.
     */
    public static Optional<Map<ResourceId, Long>> cost(Style style, Stockpile stock, int blocks) {
        var kinds = switch (style) {
            case PALISADE -> LOGS;
            case STONE -> STONES;
            case BRICK -> BRICKS;
        };
        var bill = new java.util.LinkedHashMap<ResourceId, Long>();
        long owed = blocks;
        for (var kind : kinds) {
            long taken = Math.min(owed, stock.amount(kind));
            if (taken > 0) {
                bill.put(kind, taken);
                owed -= taken;
            }
        }
        return owed > 0 ? Optional.empty() : Optional.of(Map.copyOf(bill));
    }

    /** Takes the bill of {@code blocks} blocks from the stock; false (nothing taken) if it cannot pay. */
    public static boolean pay(Style style, Stockpile stock, int blocks) {
        var bill = cost(style, stock, blocks);
        bill.ifPresent(items -> items.forEach(stock::withdrawUpTo));
        return bill.isPresent();
    }

    /** Whether the palisade's column at {@code (x, z)} has a stake on top: every other one. */
    public static boolean stake(int x, int z) {
        return Math.floorMod(x + z, 2) == 0;
    }

    /** How a block of a wall of whole blocks has weathered: moss, cracks, or neither. */
    public enum Weathering {
        NONE, MOSSY, CRACKED
    }

    /**
     * How the block of wall at {@code (x, y, z)} has weathered, the same block always the same way.
     * Only the courses between the wall's foot and its walk weather ({@code course} 0 is its
     * foot, {@code courses - 1} its walk): a cobblestone wall gets moss on about one block in
     * five, a brick wall moss and cracks on about one in eight each.
     */
    public static Weathering weathering(Style style, int x, int y, int z, int course, int courses) {
        if (!style.walkable() || course <= 0 || course >= courses - 1) {
            return Weathering.NONE;
        }
        // A plain integer hash of the block: no randomness, the same wall always looks the same.
        long h = x * 0x9E3779B97F4A7C15L ^ y * 0xC2B2AE3D27D4EB4FL ^ z * 0x165667B19E3779F9L;
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 32;
        int roll = (int) Math.floorMod(h, 40L);
        if (style == Style.STONE) {
            return roll < 8 ? Weathering.MOSSY : Weathering.NONE;
        }
        return roll < 5 ? Weathering.MOSSY : roll < 10 ? Weathering.CRACKED : Weathering.NONE;
    }

    /**
     * Whether the column {@code (wx, wz)} is one of the up to {@value #MAX_AXIS_GATES} gateways the
     * axes through {@code center} cut on the ring, and one of the first {@code maxGates} of them: the
     * south approach (the x line, below the center) first, then north, then east (the z line, past
     * the center), then west — so a village short of guards keeps the gates nearest its main approach
     * and closes the rest, rather than a quarter of each.
     */
    private static boolean isGate(int wx, int wz, Position center, int maxGates) {
        boolean onXLine = Math.abs(wx - center.x()) <= GATE_WIDTH / 2;
        boolean onZLine = Math.abs(wz - center.z()) <= GATE_WIDTH / 2;
        if (!onXLine && !onZLine) {
            return false;
        }
        int index = onXLine ? (wz < center.z() ? 0 : 1) : (wx < center.x() ? 2 : 3);
        return index < maxGates;
    }

    private static boolean gate(int along, int middle) {
        return Math.abs(along - middle) <= GATE_WIDTH / 2;
    }

    private static void add(List<Position> columns, int x, int z, boolean wall) {
        if (wall) {
            columns.add(new Position(x, 0, z));
        }
    }
}
