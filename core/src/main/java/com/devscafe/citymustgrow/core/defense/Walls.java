package com.devscafe.citymustgrow.core.defense;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Stockpile;
import com.devscafe.citymustgrow.core.village.VillageTier;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The wall the cartographer raises round a village that has its town hall. It follows the shape
 * of the whole village ({@link #outline}): {@link #MARGIN} blocks out from every bed, workplace and
 * lot (what the guards' rounds go round), gaps between houses narrower than twice
 * {@link #CLOSING} closed, so it hugs the village rather than boxing in the town hall (fifth
 * playtest). It is open {@link #GATE_WIDTH} wide where it crosses the four cardinal lines through
 * the center (villagers cannot open gates) and wherever a way crosses it. It grows sturdier with
 * the village: a palisade of fences, then a cobblestone wall, then a stone brick wall two blocks
 * high. A village waits for the material of its tier rather than mixing them. A village too spread
 * out ({@link #MAX_LENGTH}) is not walled.
 */
public final class Walls {

    /** The wall stands this far out from the village's beds, workplaces and lot corners. */
    public static final int MARGIN = 10;
    /** Gaps in the village narrower than twice this are walled across, not round. */
    public static final int CLOSING = 8;
    /** The longest wall a village builds, in columns. */
    public static final int MAX_LENGTH = 900;
    /** The first wall's margin, round the lots only: its columns are taken down if the new wall leaves them inside. */
    public static final int LEGACY_MARGIN = 6;
    public static final int GATE_WIDTH = 3;
    /** The plaza around the center counts as part of the village. */
    public static final int PLAZA = 4;
    public static final int MAX_PERIMETER = 480;
    /** Chamfer distance steps: straight and diagonal, so grown shapes come out round, not square. */
    private static final int STRAIGHT = 3;
    private static final int DIAGONAL = 4;
    /** The cartographer builds in daylight (time of day), and goes home at dusk. */
    public static final long WORK_STARTS = 1_000;
    public static final long WORK_ENDS = 11_000;

    public enum Style {
        /** An oak fence, one high: a log a column. */
        PALISADE(1),
        /** A cobblestone wall, one high: a cobblestone a column. */
        STONE(1),
        /** A stone brick wall, two high: two stones a column. */
        BRICK(2);

        private final int height;

        Style(int height) {
            this.height = height;
        }

        public int height() {
            return height;
        }
    }

    private static final List<ResourceId> LOGS = List.of("oak", "spruce", "birch", "dark_oak", "acacia", "jungle",
            "cherry", "mangrove").stream().map(wood -> ResourceId.parse(wood + "_log")).toList();
    private static final List<ResourceId> STONES = List.of(ResourceId.parse("cobblestone"));
    private static final List<ResourceId> BRICKS = List.of(ResourceId.parse("stone_bricks"), ResourceId.parse("stone"),
            ResourceId.parse("cobblestone"));

    private Walls() {
    }

    /** The wall a village of this tier builds; none before its town hall. */
    public static Optional<Style> styleFor(int tier) {
        if (tier < VillageTier.VILLAGE) {
            return Optional.empty();
        }
        if (tier >= VillageTier.CITY) {
            return Optional.of(Style.BRICK);
        }
        return Optional.of(tier >= VillageTier.TOWN ? Style.STONE : Style.PALISADE);
    }

    public static boolean isWorkingHours(long dayTime) {
        long time = Math.floorMod(dayTime, 24_000L);
        return time >= WORK_STARTS && time < WORK_ENDS;
    }

    /**
     * The columns of the wall round the village outlined by {@code points} (its beds, workplaces
     * and lot corners), y 0 (the ground decides the height), going round the center, gateways left
     * out. The wall is closed: every column touches the next one side by side, so nothing slips
     * through at a corner. Empty if there is nothing to wall or it would be longer than
     * {@link #MAX_LENGTH}.
     */
    public static List<Position> outline(List<Position> points, Position center) {
        return outline(points, center, true);
    }

    /**
     * As {@link #outline(List, Position)}; with {@code axisGates} false no gateway is cut on the
     * cardinal lines through the center (RP.6: a village whose ways cross the ring has its gates
     * there, where its people walk, and the wall is whole elsewhere).
     */
    public static List<Position> outline(List<Position> points, Position center, boolean axisGates) {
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
        var grown = within(distances(sources, width, depth), (MARGIN + CLOSING) * STRAIGHT);
        var outside = new boolean[grown.length];
        for (int i = 0; i < grown.length; i++) {
            outside[i] = !grown[i];
        }
        var fromOutside = distances(outside, width, depth);
        var village = new boolean[grown.length];
        for (int i = 0; i < grown.length; i++) {
            village[i] = grown[i] && fromOutside[i] > CLOSING * STRAIGHT;
        }
        var open = reachableFromBorder(village, width, depth);
        var columns = new ArrayList<Position>();
        for (int z = 0; z < depth; z++) {
            for (int x = 0; x < width; x++) {
                if (!village[x + z * width] || !touches(open, x, z, width, depth)) {
                    continue;
                }
                int wx = x + minX;
                int wz = z + minZ;
                boolean gate = axisGates
                        && (Math.abs(wx - center.x()) <= GATE_WIDTH / 2 || Math.abs(wz - center.z()) <= GATE_WIDTH / 2);
                if (!gate) {
                    columns.add(new Position(wx, 0, wz));
                }
            }
        }
        if (columns.size() > MAX_LENGTH) {
            return List.of();
        }
        columns.sort(Comparator.comparingDouble((Position at) -> Math.atan2(at.z() - center.z(), at.x() - center.x()))
                .thenComparing(Comparator.naturalOrder()));
        return List.copyOf(columns);
    }

    /** Chamfer distance (in thirds of a block) from each cell to the nearest source cell. */
    private static int[] distances(boolean[] sources, int width, int depth) {
        int far = Integer.MAX_VALUE / 2;
        var distance = new int[sources.length];
        for (int i = 0; i < sources.length; i++) {
            distance[i] = sources[i] ? 0 : far;
        }
        for (int z = 0; z < depth; z++) {
            for (int x = 0; x < width; x++) {
                int i = x + z * width;
                if (x > 0) {
                    distance[i] = Math.min(distance[i], distance[i - 1] + STRAIGHT);
                }
                if (z > 0) {
                    distance[i] = Math.min(distance[i], distance[i - width] + STRAIGHT);
                    if (x > 0) {
                        distance[i] = Math.min(distance[i], distance[i - width - 1] + DIAGONAL);
                    }
                    if (x + 1 < width) {
                        distance[i] = Math.min(distance[i], distance[i - width + 1] + DIAGONAL);
                    }
                }
            }
        }
        for (int z = depth - 1; z >= 0; z--) {
            for (int x = width - 1; x >= 0; x--) {
                int i = x + z * width;
                if (x + 1 < width) {
                    distance[i] = Math.min(distance[i], distance[i + 1] + STRAIGHT);
                }
                if (z + 1 < depth) {
                    distance[i] = Math.min(distance[i], distance[i + width] + STRAIGHT);
                    if (x + 1 < width) {
                        distance[i] = Math.min(distance[i], distance[i + width + 1] + DIAGONAL);
                    }
                    if (x > 0) {
                        distance[i] = Math.min(distance[i], distance[i + width - 1] + DIAGONAL);
                    }
                }
            }
        }
        return distance;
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

    /** Whether the cell has an open (outside) cell among its eight neighbours. */
    private static boolean touches(boolean[] open, int x, int z, int width, int depth) {
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                int nx = x + dx;
                int nz = z + dz;
                if ((dx != 0 || dz != 0) && nx >= 0 && nz >= 0 && nx < width && nz < depth && open[nx + nz * width]) {
                    return true;
                }
            }
        }
        return false;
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

    /** The bill for one column of wall, if the stock can pay it. */
    public static Optional<Map<ResourceId, Long>> cost(Style style, Stockpile stock) {
        var kinds = switch (style) {
            case PALISADE -> LOGS;
            case STONE -> STONES;
            case BRICK -> BRICKS;
        };
        long amount = style.height();
        return kinds.stream().filter(item -> stock.amount(item) >= amount).findFirst()
                .map(item -> Map.of(item, amount));
    }

    /** Takes one column's bill from the stock; false (nothing taken) if it cannot pay. */
    public static boolean pay(Style style, Stockpile stock) {
        var bill = cost(style, stock);
        bill.ifPresent(items -> items.forEach(stock::withdrawUpTo));
        return bill.isPresent();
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
