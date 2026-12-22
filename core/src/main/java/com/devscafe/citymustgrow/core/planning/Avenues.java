package com.devscafe.citymustgrow.core.planning;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeMap;

/**
 * The avenues of a village: the lines its ways leave its square along, each straight out from the
 * {@code center} at a bearing. They are drawn from the
 * world's seed and the center, so a village has the same ones whenever it is asked, and never run
 * along the grid: a village is no chessboard. No lot is planned across one ({@link #crosses}), and
 * land along one counts as nearer the square than land between two ({@link #reach}), so the village
 * grows out in arms, its houses along its avenues. The village lays an avenue as it builds along
 * it, out to each lot that fronts it ({@link #towards}).
 */
public record Avenues(Position center, List<Arm> arms) {

    /** One avenue: its bearing in degrees (0 to the east, 90 to the south), and what a block along it advances east and south. */
    public record Arm(int bearing, double east, double south) {

        static Arm at(int bearing) {
            double radians = StrictMath.toRadians(bearing);
            return new Arm(bearing, StrictMath.cos(radians), StrictMath.sin(radians));
        }

        /** How far out along the avenue the point {@code dx, dz} from the square lies; negative behind the square. */
        double along(double dx, double dz) {
            return dx * east + dz * south;
        }

        /** How far to the side of the avenue's line the point {@code dx, dz} from the square lies. */
        double off(double dx, double dz) {
            return Math.abs(dx * south - dz * east);
        }
    }

    /** No avenues: every lot is free and land is as far as it lies, as before villages had them. */
    public static final Avenues NONE = new Avenues(Position.ORIGIN, List.of());

    /** The heart of the village round its square: the avenues leave from its edge, and no lot within it is in their way. */
    public static final int HEART = 12;
    /** Columns kept free of lots to each side of the columns an avenue's line runs along: a street's width and a verge. */
    public static final int CLEAR = 3;
    /** A lot fronts an avenue when its middle lies, past the heart, within this many columns and half its longer side of the line. */
    public static final int FRONTAGE = 8;
    /** An avenue is laid as wide as a street. */
    public static final int WIDTH = Streets.WIDTH;
    /** An avenue is laid as far as it is walked: it stops where the ground steps more than this. */
    static final int STEP = 1;
    /** Land counts as further from the square by this much of its distance from the nearest avenue: an arm reaches twice as far as the land beside it is deep. */
    static final double PULL = 1.0;
    /** An avenue runs at least this many degrees off the grid's axes. */
    static final int OFF_GRID = 15;
    /** Avenues are spread evenly round the square, each turned up to this many degrees either way. */
    static final int TURN = 12;
    /** A village has this many avenues, or one more. */
    static final int FEWEST = 3;

    private static final long SALT = 0x4156454E55455331L;
    private static final int ROUND = 360;
    private static final int QUARTER = 90;

    public Avenues {
        arms = List.copyOf(arms);
    }

    /** Avenues out of {@code center} at these bearings. */
    public static Avenues at(Position center, int... bearings) {
        return new Avenues(center, java.util.Arrays.stream(bearings).mapToObj(Arm::at).toList());
    }

    /** The bearing of each avenue, in degrees. */
    public List<Integer> bearings() {
        return arms.stream().map(Arm::bearing).toList();
    }

    /** The avenues of the village at {@code center} in the world of {@code worldSeed}. */
    public static Avenues of(long worldSeed, Position center) {
        var draw = SimRandom.seeded(worldSeed).fork(SALT).fork(center.x()).fork(center.z());
        int count = FEWEST + draw.nextInt(2);
        int first = draw.nextInt(ROUND);
        var arms = new ArrayList<Arm>();
        for (int arm = 0; arm < count; arm++) {
            arms.add(Arm.at(offTheGrid(Math.floorMod(first + arm * ROUND / count + draw.nextInt(2 * TURN + 1) - TURN, ROUND))));
        }
        return new Avenues(center, arms);
    }

    /** {@code bearing}, turned away from the nearest axis of the grid if it runs within {@link #OFF_GRID} degrees of it. */
    private static int offTheGrid(int bearing) {
        int pastAxis = Math.floorMod(bearing + QUARTER / 2, QUARTER) - QUARTER / 2;
        int turn = Math.abs(pastAxis) >= OFF_GRID ? 0 : (pastAxis >= 0 ? OFF_GRID : -OFF_GRID) - pastAxis;
        return Math.floorMod(bearing + turn, ROUND);
    }

    /**
     * Whether {@code lot} stands in the way of an avenue: past the {@link #HEART}, one of its
     * columns lies on the columns the line runs along or within {@link #CLEAR} columns of them.
     */
    public boolean crosses(Lot lot) {
        double fromX = lot.origin().x() - CLEAR - (center.x() + 0.5);
        double toX = lot.maxX() + 1 + CLEAR - (center.x() + 0.5);
        double fromZ = lot.origin().z() - CLEAR - (center.z() + 0.5);
        double toZ = lot.maxZ() + 1 + CLEAR - (center.z() + 0.5);
        for (var arm : arms) {
            var along = Stretch.PAST_THE_HEART.within(fromX, toX, arm.east()).within(fromZ, toZ, arm.south());
            if (along.from() <= along.to()) {
                return true;
            }
        }
        return false;
    }

    /** The stretch of a line out of the square, by its distance along it, still inside the sides of a box looked at so far. */
    private record Stretch(double from, double to) {

        private static final Stretch PAST_THE_HEART = new Stretch(HEART, Double.POSITIVE_INFINITY);
        private static final Stretch NOWHERE = new Stretch(1, 0);
        private static final double LEVEL = 1e-9;

        /** This stretch, less what lies outside {@code low..high} on an axis the line advances {@code step} along per block. */
        Stretch within(double low, double high, double step) {
            if (Math.abs(step) < LEVEL) {
                return low <= 0 && high >= 0 ? this : NOWHERE;
            }
            double one = low / step;
            double other = high / step;
            return new Stretch(Math.max(from, Math.min(one, other)), Math.min(to, Math.max(one, other)));
        }
    }

    /**
     * How far from the square the land {@code dx, dz} from its center counts as lying: its distance,
     * and {@link #PULL} of its distance from the nearest avenue. Its distance alone with no avenue.
     */
    public double reach(int dx, int dz) {
        double distance = Math.sqrt((double) dx * dx + (double) dz * dz);
        // Land behind the square is off an avenue by all its distance: an avenue runs one way.
        double off = arms.isEmpty() ? 0 : distance;
        for (var arm : arms) {
            if (arm.along(dx, dz) > 0) {
                off = Math.min(off, arm.off(dx, dz));
            }
        }
        return distance + PULL * off;
    }

    /**
     * The columns of avenue the village lays to reach {@code lot}, each at the height of its ground:
     * of the avenue the lot fronts ({@link #FRONTAGE}), from the edge of the heart out to where the
     * lot ends, {@link #WIDTH} wide. Only natural, dry ground off every one of {@code lots} is laid,
     * and a column that is a way already is walked and left. A lot in its line (the town hall, at
     * the square) is gone round: the avenue goes on past it. It stops at water, at anything else
     * that stands in its line and where the ground steps more than a block: it is laid as far as it
     * can be walked. None for a lot that fronts no avenue.
     */
    public List<Position> towards(Lot lot, List<Lot> lots, Terrain terrain) {
        double dx = lot.origin().x() + lot.width() / 2.0 - (center.x() + 0.5);
        double dz = lot.origin().z() + lot.depth() / 2.0 - (center.z() + 0.5);
        double half = Math.max(lot.width(), lot.depth()) / 2.0;
        return arms.stream()
                .filter(arm -> arm.along(dx, dz) > HEART && arm.off(dx, dz) <= FRONTAGE + half)
                .min(Comparator.comparingDouble(arm -> arm.off(dx, dz)))
                .map(arm -> laid(arm, arm.along(dx, dz) + half, lots, terrain))
                .orElse(List.of());
    }

    /** The avenue of {@code arm} from the heart out to {@code end} along it, as {@link #towards} lays it. */
    private List<Position> laid(Arm arm, double end, List<Lot> lots, Terrain terrain) {
        var laid = new TreeMap<Long, Position>();
        // Across an avenue that runs mostly east or west is north and south, and the other way round.
        int acrossX = Math.abs(arm.east()) >= Math.abs(arm.south()) ? 0 : 1;
        Terrain.Column before = null;
        for (var at : line(arm, end)) {
            if (built(lots, at[0], at[1])) {
                before = null;
                continue;
            }
            var ground = terrain.column(at[0], at[1]);
            boolean walked = ground.surface() == Terrain.Surface.WAY || LotPlanner.buildable(ground.surface());
            if (!walked || before != null && Math.abs(ground.groundY() - before.groundY()) > STEP) {
                break;
            }
            before = ground;
            for (int side = -WIDTH / 2; side <= WIDTH / 2; side++) {
                int x = at[0] + side * acrossX;
                int z = at[1] + side * (1 - acrossX);
                var beside = terrain.column(x, z);
                if (LotPlanner.buildable(beside.surface()) && beside.groundY() == ground.groundY() && !built(lots, x, z)) {
                    laid.put((long) x << 32 ^ z & 0xFFFFFFFFL, new Position(x, beside.groundY(), z));
                }
            }
        }
        return List.copyOf(laid.values());
    }

    private static boolean built(List<Lot> lots, int x, int z) {
        return lots.stream().anyMatch(lot -> x >= lot.origin().x() && x <= lot.maxX() && z >= lot.origin().z() && z <= lot.maxZ());
    }

    /** The columns the line of {@code arm} runs along from the heart out to {@code end}, each {@code {x, z}} and beside the one before. */
    private List<int[]> line(Arm arm, double end) {
        var columns = new ArrayList<int[]>();
        for (double along = HEART; along <= end; along += 0.5) {
            int x = center.x() + (int) Math.floor(0.5 + along * arm.east());
            int z = center.z() + (int) Math.floor(0.5 + along * arm.south());
            int[] before = columns.isEmpty() ? new int[] {x, z} : columns.getLast();
            if (before[0] != x && before[1] != z) {
                // A step across a corner: the column between, so the line is walked side to side.
                columns.add(new int[] {x, before[1]});
            }
            if (columns.isEmpty() || before[0] != x || before[1] != z) {
                columns.add(new int[] {x, z});
            }
        }
        return columns;
    }
}
