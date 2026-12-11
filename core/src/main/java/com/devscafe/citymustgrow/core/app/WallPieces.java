package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.core.defense.WallPlan;
import com.devscafe.citymustgrow.core.defense.WallPosts;
import com.devscafe.citymustgrow.core.defense.Walls;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.structure.Brief;
import com.devscafe.citymustgrow.core.structure.Palettes;
import com.devscafe.citymustgrow.core.structure.StructureRecipe;
import com.devscafe.citymustgrow.core.structure.Structures;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BiPredicate;
import java.util.function.ToIntBiFunction;

/**
 * Where a village's wall has its towers and its gatehouses (docs/decisions/muralha-torres-portoes.md,
 * section 3): the generators' {@code wall_tower} and {@code gatehouse}, set across the wall's ring.
 *
 * <ul>
 * <li>Only a wall of whole blocks has them ({@link Walls.Style#walkable}): a palisade keeps its
 * plain fence. Their palette is the landscape's in the tier of the wall's style (cobblestone: a
 * village's stone; stone bricks: a town's brick), not of the village's level, so they match it.
 * <li>A gatehouse stands over each gateway of the ring no wider than {@link Walls#GATE_WIDTH}
 * (where it crosses the cardinal lines or a way), its passage over the gap.
 * <li>A tower stands at each turn of the ring (on the straight stretch it ends, its end against
 * the turn), then about every {@link #SPACING} columns along the rest, never nearer than
 * {@link #GATE_CLEARANCE} columns of wall to a gatehouse.
 * <li>Each is set only where the ring runs straight through it, nothing else is under it (the
 * ring folding back, a lot), its ground is about level ({@link #LEVEL}), and the wall either side
 * meets its stubs within a block of its walk; else the place is skipped.
 * <li>A piece already standing (or being raised) is kept while the ring still runs through it the
 * same way and the wall is of the same style; one that is not is for taking down.
 * </ul>
 *
 * <p>Everything is decided from the ring's order and what was found along it, so the same ring
 * always gets the same pieces.
 */
public final class WallPieces {

    /** Towers stand about this many columns apart along the wall: three archers' posts. */
    public static final int SPACING = 3 * WallPosts.SPACING;
    /** Two towers at turns stand at least this many columns apart (middle to middle). */
    public static final int APART = 12;
    /** Columns of plain wall at least between a tower and a gatehouse. */
    public static final int GATE_CLEARANCE = 8;
    /** The ground under a piece may be this much above or below its floor: the builder levels the rest. */
    public static final int LEVEL = 2;
    /** The wall either side may meet a piece's walk this much higher or lower. */
    public static final int STEP = 1;

    /**
     * The ring the pieces stand on, as found in the world.
     *
     * @param order    the ring's columns (y 0) in the order the wall runs ({@link Walls#outline}), gateways included
     * @param found    what was found at each column of it ({@link WallPlan.Column})
     * @param inside   whether a column is inside the ring
     * @param groundAt the floor of a column off the ring (the first free block over firm ground,
     *                 paths and pavings included), or {@link Integer#MIN_VALUE} where nothing can stand
     * @param taken    whether a column is spoken for (a lot of the village)
     */
    public record Ring(List<Position> order, Map<Position, WallPlan.Column> found, BiPredicate<Integer, Integer> inside,
                       ToIntBiFunction<Integer, Integer> groundAt, BiPredicate<Integer, Integer> taken) {

        public Ring {
            order = List.copyOf(order);
            found = Map.copyOf(found);
            Objects.requireNonNull(inside, "inside");
            Objects.requireNonNull(groundAt, "groundAt");
            Objects.requireNonNull(taken, "taken");
        }
    }

    /** A size a piece may take, the likeliest first. */
    private record Size(int width, int depth, int floors) {
    }

    private WallPieces() {
    }

    /** The seed a village's pieces are drawn from: its own, as its buildings'. */
    public static long seed(VillageId village) {
        var id = village.value();
        return SimRandom.seeded(id.getMostSignificantBits() ^ id.getLeastSignificantBits()).fork(0x57A11L).nextLong();
    }

    /** The palette of a wall's pieces: the landscape's, in the tier of the wall's style. */
    public static String palette(Landscape landscape, Walls.Style style) {
        return Palettes.forVillage(landscape, switch (style) {
            case PALISADE -> Palettes.Tier.WOOD;
            case STONE -> Palettes.Tier.STONE;
            case BRICK -> Palettes.Tier.BRICK;
        });
    }

    /**
     * The pieces of the wall: those of {@code standing} the ring still runs through (in the same
     * style), then the gatehouses, the towers at the turns and the towers between, as they fit.
     * None for a palisade.
     */
    public static List<WallPiece> plan(Ring ring, Walls.Style style, Landscape landscape, long seed,
                                       Collection<WallPiece> standing) {
        if (!style.walkable() || ring.order().isEmpty()) {
            return List.of();
        }
        return new Planner(ring, style, palette(landscape, style), seed).plan(standing);
    }

    /** One planning: the ring's index and the pieces chosen so far. */
    private static final class Planner {

        private final Ring ring;
        private final Walls.Style style;
        private final String palette;
        private final long seed;
        private final List<Position> order;
        private final Map<Position, Integer> index = new TreeMap<>();
        private final WallPlan base;
        private final List<WallPiece> chosen = new ArrayList<>();

        Planner(Ring ring, Walls.Style style, String palette, long seed) {
            this.ring = ring;
            this.style = style;
            this.palette = palette;
            this.seed = seed;
            this.order = ring.order();
            for (int i = 0; i < order.size(); i++) {
                index.putIfAbsent(order.get(i), i);
            }
            this.base = WallPlan.of(ring.found(), style);
        }

        List<WallPiece> plan(Collection<WallPiece> standing) {
            for (var piece : standing) {
                if (stillStands(piece)) {
                    chosen.add(piece);
                }
            }
            int n = order.size();
            // The gatehouses: over every gap of the ring narrow enough, in the ring's order.
            for (int i = 0; i < n; i++) {
                if (ground(i) != WallPlan.Ground.WAY || ground(i - 1) == WallPlan.Ground.WAY) {
                    continue;
                }
                int width = 1;
                while (width <= Walls.GATE_WIDTH && ground(i + width) == WallPlan.Ground.WAY) {
                    width++;
                }
                if (width <= Walls.GATE_WIDTH) {
                    place(WallPiece.Kind.GATEHOUSE, i + (width - 1) / 2);
                }
            }
            // The towers at the turns: at the end of a straight stretch, against the turn; the
            // likeliest size at every turn it fits, before a smaller one where it does not.
            for (var size : sizes(WallPiece.Kind.TOWER)) {
                int half = (size.depth() - 1) / 2;
                for (int i = 0; i < n; i++) {
                    boolean turnAhead = straight(i, -half, half + 1) && !straight(i, -half, half + 2);
                    boolean turnBehind = straight(i, -half - 1, half) && !straight(i, -half - 2, half);
                    if (turnAhead || turnBehind) {
                        place(WallPiece.Kind.TOWER, i, size, APART);
                    }
                }
            }
            // The towers between: wherever the wall has none for a while.
            for (int i = 0; i < n; i++) {
                place(WallPiece.Kind.TOWER, i);
            }
            return List.copyOf(chosen);
        }

        /** Whether a piece already standing still stands across the ring the same way. */
        private boolean stillStands(WallPiece piece) {
            if (!piece.recipe().palette().equals(palette)
                    || !piece.line().stream().allMatch(ring.found()::containsKey)
                    || chosen.stream().anyMatch(other -> overlaps(piece, other))) {
                return false;
            }
            var line = Set.copyOf(piece.line());
            if (piece.footprint().stream().anyMatch(cell -> !line.contains(cell) && ring.found().containsKey(cell))) {
                return false;
            }
            var in = piece.inward();
            return insideToward(piece.center(), in.x(), in.z());
        }

        /** Places the likeliest piece of a kind that fits at the ring's {@code i}-th column, if one does. */
        private boolean place(WallPiece.Kind kind, int i) {
            for (var size : sizes(kind)) {
                if (place(kind, i, size, SPACING)) {
                    return true;
                }
            }
            return false;
        }

        private boolean place(WallPiece.Kind kind, int i, Size size, int apart) {
            var piece = fit(kind, i, size);
            if (piece.isEmpty() || !farEnough(piece.get(), i, apart)) {
                return false;
            }
            var recipe = Structures.design(new Brief(kind.type(), size.floors(), 0, size.width(), size.width(), size.depth(),
                    size.depth(), palette, Long.MAX_VALUE, pieceSeed(piece.get().center())));
            if (recipe.isEmpty()) {
                return false;
            }
            chosen.add(new WallPiece(kind, recipe.get(), piece.get().center(), piece.get().rotation(), piece.get().floor()));
            return true;
        }

        /** The piece of that size as it would stand with its middle at the ring's {@code i}-th column, if it fits there. */
        private Optional<WallPiece> fit(WallPiece.Kind kind, int i, Size size) {
            var center = at(i);
            var found = ring.found().get(center);
            int half = (size.depth() - 1) / 2;
            if (found == null || !straight(i, -half, half)) {
                return Optional.empty();
            }
            var next = at(i + 1);
            var step = next.x() != center.x() ? new Position(1, 0, 0) : new Position(0, 0, 1);
            int rotation;
            if (step.x() == 0) {
                rotation = insideToward(center, 1, 0) && !insideToward(center, -1, 0) ? 0
                        : insideToward(center, -1, 0) && !insideToward(center, 1, 0) ? 2 : -1;
            } else {
                rotation = insideToward(center, 0, 1) && !insideToward(center, 0, -1) ? 1
                        : insideToward(center, 0, -1) && !insideToward(center, 0, 1) ? 3 : -1;
            }
            if (rotation < 0) {
                return Optional.empty();
            }
            int floor = found.floor();
            // A stand-in recipe of the right size, to measure the piece by before it is drawn.
            var measure = new StructureRecipe(kind.type(), 1, size.width(), size.depth(), size.floors(), 0, palette, 0L);
            var piece = new WallPiece(kind, measure, center, rotation, floor);
            if (chosen.stream().anyMatch(other -> overlaps(piece, other))) {
                return Optional.empty();
            }
            for (int k = -half; k <= half; k++) {
                var column = at(i + k);
                var ground = ring.found().get(column);
                boolean passage = kind == WallPiece.Kind.GATEHOUSE && Math.abs(k) <= Walls.GATE_WIDTH / 2;
                boolean firm = ground.ground() == WallPlan.Ground.LAND && base.top(column).isPresent();
                boolean ok = passage ? firm || ground.ground() == WallPlan.Ground.WAY : firm;
                if (!ok || Math.abs(ground.floor() - floor) > LEVEL) {
                    return Optional.empty();
                }
            }
            var line = Set.copyOf(piece.line());
            for (var cell : piece.footprint()) {
                if (line.contains(cell)) {
                    continue;
                }
                if (ring.found().containsKey(cell) || ring.taken().test(cell.x(), cell.z())) {
                    return Optional.empty();
                }
                int ground = ring.groundAt().applyAsInt(cell.x(), cell.z());
                if (ground == Integer.MIN_VALUE || Math.abs(ground - floor) > LEVEL) {
                    return Optional.empty();
                }
            }
            // The wall either side meets the piece's stubs about level with its walk.
            int walk = floor + Walls.RAMPART;
            for (int end : new int[] {-half - 1, half + 1}) {
                var beyond = new Position(center.x() + step.x() * end, 0, center.z() + step.z() * end);
                var top = base.top(beyond);
                if (top.isPresent() && Math.abs(top.getAsInt() - walk) > STEP) {
                    return Optional.empty();
                }
            }
            return Optional.of(piece);
        }

        /** Whether the piece keeps its distance from the others: {@code apart} from towers, the clearance from gatehouses. */
        private boolean farEnough(WallPiece piece, int i, int apart) {
            for (var other : chosen) {
                var at = index.get(other.center());
                if (at == null) {
                    continue;
                }
                int d = Math.abs(at - i);
                d = Math.min(d, order.size() - d);
                boolean gate = piece.kind() == WallPiece.Kind.GATEHOUSE || other.kind() == WallPiece.Kind.GATEHOUSE;
                int between = d - piece.halfAlong() - other.halfAlong() - 1;
                if (gate ? piece.kind() != other.kind() && between < GATE_CLEARANCE || between < 1 : d < apart) {
                    return false;
                }
            }
            return true;
        }

        /** Whether the columns of the ring from {@code i + from} to {@code i + to} lie in one straight line. */
        private boolean straight(int i, int from, int to) {
            if (to - from + 1 > order.size()) {
                return false;
            }
            var center = at(i);
            var next = at(i + 1);
            int dx = next.x() - center.x();
            int dz = next.z() - center.z();
            if (Math.abs(dx) + Math.abs(dz) != 1) {
                return false;
            }
            for (int k = from; k <= to; k++) {
                var column = at(i + k);
                if (column.x() != center.x() + dx * k || column.z() != center.z() + dz * k) {
                    return false;
                }
            }
            return true;
        }

        private boolean insideToward(Position center, int dx, int dz) {
            return ring.inside().test(center.x() + dx, center.z() + dz) || ring.inside().test(center.x() + 2 * dx, center.z() + 2 * dz);
        }

        private Position at(int i) {
            return order.get(Math.floorMod(i, order.size()));
        }

        private WallPlan.Ground ground(int i) {
            var found = ring.found().get(at(i));
            return found == null ? WallPlan.Ground.UNKNOWN : found.ground();
        }

        private long pieceSeed(Position center) {
            return SimRandom.seeded(seed).fork(center.x() * 73_856_093L ^ center.z() * 83_492_791L).nextLong();
        }

        /** The sizes of a kind of piece in the wall's style, the likeliest first: a city's are bigger. */
        private List<Size> sizes(WallPiece.Kind kind) {
            boolean city = style == Walls.Style.BRICK;
            return switch (kind) {
                case TOWER -> city ? List.of(new Size(9, 9, 2), new Size(7, 7, 1)) : List.of(new Size(7, 7, 1));
                case GATEHOUSE -> city ? List.of(new Size(9, 19, 1), new Size(7, 15, 1)) : List.of(new Size(7, 15, 1));
            };
        }
    }

    /** Whether two pieces stand within a column of each other. */
    private static boolean overlaps(WallPiece one, WallPiece other) {
        return one.lot().overlaps(other.lot(), 1);
    }
}
