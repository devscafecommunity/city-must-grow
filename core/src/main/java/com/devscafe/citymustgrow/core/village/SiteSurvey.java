package com.devscafe.citymustgrow.core.village;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Where a village the world generates really stands, planned from the seed (playtest 2026-12-22:
 * "use the seed to plan the terrain"): the land round the start the game chose, read from the
 * generator's noise on a coarse grid ({@link Field}), and the places of that grid a village could
 * be seated at, the best first ({@link #ranked}). A place is as good as the dry, gently sloping
 * land round it is wide, and a little worse the farther it lies from the start. Nothing here knows
 * the game: the same field gives the same answer on any thread, in any order.
 */
public final class SiteSurvey {

    /** Blocks round a place within which its land is counted: what a walled town takes. */
    public static final int LAND_REACH = 64;
    /** The height a sample may differ from the place's and still be land a village builds on, next to it. */
    static final int GENTLE = 3;
    /** Blocks of distance that allow one more block of height: a slope of one in eight is still gentle. */
    static final int GENTLE_RUN = 8;
    /** What one sample of good land is worth, in blocks of distance from the start. */
    static final int LAND_WORTH = 8;
    /** Of the land within a level's radius, how much must be good for a village to reach that level, in hundredths. */
    static final int HOLDS_PERCENT = 60;
    /** A village is never looked for where there is less good land round it than this, in hundredths of {@link #LAND_REACH}. */
    static final int LEAST_LAND_PERCENT = 15;

    private SiteSurvey() {
    }

    /** Why a place is no place for a village. */
    public enum Refusal {
        /** It is one. */
        NONE,
        /** Water (or lava) lies on it. */
        WATER,
        /** Its floor would lie under the sea, and the game floods what is dug there. */
        BELOW_SEA,
        /** Too steep under the hall. */
        STEEP,
        /** No village of the world takes its biome. */
        BIOME,
        /** Too little land round it to build on. */
        NO_LAND
    }

    /**
     * The land round a start: {@code size} x {@code size} samples, {@code step} blocks apart, the
     * start in the middle ({@code size} is odd). {@code tops} holds each sample's highest block and
     * {@code wet} whether a fluid lies on it, row by row (index {@code column + row * size}).
     */
    public record Field(int step, int size, int[] tops, boolean[] wet, int seaLevel) {

        public Field {
            Objects.requireNonNull(tops, "tops");
            Objects.requireNonNull(wet, "wet");
            if (step <= 0 || size <= 0 || size % 2 == 0 || tops.length != size * size || wet.length != size * size) {
                throw new IllegalArgumentException("a field is an odd square of samples: step " + step + ", size " + size);
            }
            tops = tops.clone();
            wet = wet.clone();
        }

        /** Samples from the middle to an edge. */
        public int half() {
            return size / 2;
        }

        int index(int column, int row) {
            return (column + half()) + (row + half()) * size;
        }

        boolean within(int column, int row) {
            return Math.abs(column) <= half() && Math.abs(row) <= half();
        }

        /** The top of the sample {@code column}, {@code row} samples from the middle. */
        public int top(int column, int row) {
            return tops[index(column, row)];
        }

        /** Whether the sample {@code column}, {@code row} samples from the middle is dry land above the sea. */
        public boolean dry(int column, int row) {
            int index = index(column, row);
            return !wet[index] && tops[index] >= seaLevel;
        }
    }

    /**
     * A place of the grid a village could be seated at.
     *
     * @param dx        blocks east of the start
     * @param dz        blocks south of the start
     * @param land      samples of good land within {@link #LAND_REACH} of it
     * @param around    samples within {@link #LAND_REACH} of it (inside the field)
     * @param mostLevel the highest level its land holds ({@link #mostLevel})
     */
    public record Candidate(int dx, int dz, int land, int around, int mostLevel) {

        /** Its worth: wide land first, then near the start. */
        public int score() {
            return land * LAND_WORTH - (int) Math.round(Math.sqrt((double) dx * dx + (double) dz * dz));
        }

        /** Its good land, in hundredths of what lies round it. */
        public int landPercent() {
            return around == 0 ? 0 : land * 100 / around;
        }
    }

    /**
     * The places of {@code field} within {@code mostOffset} blocks of the start (on each axis) that
     * are dry, above the sea and have land round them, the best first; ties go to the nearer, then
     * to the smaller {@code dx}, then {@code dz}. Empty over open sea or broken land.
     */
    public static List<Candidate> ranked(Field field, int mostOffset) {
        Objects.requireNonNull(field, "field");
        int reach = Math.min(field.half(), Math.max(0, mostOffset) / field.step());
        var found = new ArrayList<Candidate>();
        for (int row = -reach; row <= reach; row++) {
            for (int column = -reach; column <= reach; column++) {
                if (!field.dry(column, row)) {
                    continue;
                }
                var candidate = candidate(field, column, row);
                if (candidate.landPercent() >= LEAST_LAND_PERCENT) {
                    found.add(candidate);
                }
            }
        }
        found.sort(Comparator.comparingInt(Candidate::score).reversed()
                .thenComparingLong(candidate -> (long) candidate.dx() * candidate.dx() + (long) candidate.dz() * candidate.dz())
                .thenComparingInt(Candidate::dx)
                .thenComparingInt(Candidate::dz));
        return List.copyOf(found);
    }

    /** The place {@code column}, {@code row} samples from the start, with the land round it counted. */
    public static Candidate candidate(Field field, int column, int row) {
        int[] counted = land(field, column, row, LAND_REACH);
        return new Candidate(column * field.step(), row * field.step(), counted[0], counted[1], mostLevel(field, column, row));
    }

    /** Why the sample {@code column}, {@code row} from the start is no place, read from the coarse field alone. */
    public static Refusal refusal(Field field, int column, int row) {
        int index = field.index(column, row);
        if (field.wet[index]) {
            return Refusal.WATER;
        }
        if (field.tops[index] < field.seaLevel) {
            return Refusal.BELOW_SEA;
        }
        int[] counted = land(field, column, row, LAND_REACH);
        return counted[1] == 0 || counted[0] * 100 / counted[1] >= LEAST_LAND_PERCENT ? Refusal.NONE : Refusal.NO_LAND;
    }

    /**
     * The highest level the land round a place holds: a level holds when {@link #HOLDS_PERCENT} of
     * the samples within its radius (decision formula-das-vilas, 6.2: 20, 32, 36, 50, 56 and 85
     * blocks) are good land, and every level below it holds. A hamlet's hall always holds.
     */
    public static int mostLevel(Field field, int column, int row) {
        int most = VillageLevel.HAMLET;
        for (int level = VillageLevel.HAMLET + 1; level <= VillageLevel.CAPITAL; level++) {
            int[] counted = land(field, column, row, IsolationLevels.RADII.get(level - 1));
            if (counted[1] == 0 || counted[0] * 100 < HOLDS_PERCENT * counted[1]) {
                break;
            }
            most = level;
        }
        return most;
    }

    /**
     * The land round a site read on rings: ring {@code i} lies at the radius a village of level
     * {@code i + 1} takes ({@link IsolationLevels#radii}), and holds the tops of its points and
     * whether a fluid lies on each. {@code here} is the y of the site's floor.
     */
    public record Rings(int here, int[][] tops, boolean[][] wet, int seaLevel) {

        public Rings {
            Objects.requireNonNull(tops, "tops");
            Objects.requireNonNull(wet, "wet");
            if (tops.length != wet.length || tops.length > IsolationLevels.RADII.size()) {
                throw new IllegalArgumentException("a ring for each level's radius at most: " + tops.length);
            }
        }

        /** Good points and points at all on the rings up to {@code level}'s. */
        int[] counted(int level) {
            int good = 0;
            int all = 0;
            for (int ring = 0; ring < Math.min(level, tops.length); ring++) {
                int gentle = GENTLE + IsolationLevels.RADII.get(ring) / GENTLE_RUN;
                for (int point = 0; point < tops[ring].length; point++) {
                    all++;
                    if (!wet[ring][point] && tops[ring][point] >= seaLevel && Math.abs(tops[ring][point] - here) <= gentle) {
                        good++;
                    }
                }
            }
            return new int[] {good, all};
        }
    }

    /**
     * The highest level the land on {@code rings} holds: a level holds when {@link #HOLDS_PERCENT} of
     * the points on the rings up to its own are good land (dry, above the sea, within a gentle slope
     * of the site's floor), and every level below it holds. A hamlet's hall always holds.
     */
    public static int mostLevel(Rings rings) {
        int most = VillageLevel.HAMLET;
        for (int level = VillageLevel.HAMLET + 1; level <= Math.min(VillageLevel.CAPITAL, rings.tops().length); level++) {
            int[] counted = rings.counted(level);
            if (counted[1] == 0 || counted[0] * 100 < HOLDS_PERCENT * counted[1]) {
                break;
            }
            most = level;
        }
        return most;
    }

    /** The good land on all of {@code rings}, in hundredths. */
    public static int landPercent(Rings rings) {
        int[] counted = rings.counted(rings.tops().length);
        return counted[1] == 0 ? 0 : counted[0] * 100 / counted[1];
    }

    /** Samples of good land, and samples at all, within {@code reach} blocks of a place. */
    private static int[] land(Field field, int column, int row, int reach) {
        int span = reach / field.step();
        int here = field.top(column, row);
        int good = 0;
        int all = 0;
        for (int dr = -span; dr <= span; dr++) {
            for (int dc = -span; dc <= span; dc++) {
                long far = (long) dr * dr + (long) dc * dc;
                if (far * field.step() * field.step() > (long) reach * reach || !field.within(column + dc, row + dr)) {
                    continue;
                }
                all++;
                int run = (int) Math.round(Math.sqrt((double) far) * field.step());
                if (field.dry(column + dc, row + dr)
                        && Math.abs(field.top(column + dc, row + dr) - here) <= GENTLE + run / GENTLE_RUN) {
                    good++;
                }
            }
        }
        return new int[] {good, all};
    }
}
