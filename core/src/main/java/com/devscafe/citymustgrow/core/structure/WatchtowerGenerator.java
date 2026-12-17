package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.core.building.Facing;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import java.util.ArrayList;
import java.util.List;

/**
 * A watchtower: a slender shaft of masonry with dressed quoins on a battered foot, a stage of timber
 * for each floor asked for above the first (jettied out over the shaft on corbels where the tower
 * is wide enough), and at the top a lookout: a gallery of boards jutting out on corbels all round,
 * a rail along its edge with a lantern at each corner, posts carrying a pyramid roof that overhangs
 * them by one and ends in a finial (in a palette that builds flat, a crenellated parapet instead).
 * A stair winds up the inside round a newel from the door at its foot to a hatch in the lookout's
 * floor, so that one walks from the land to the top; the alarm bell may hang there.
 *
 * <p>The tower is square and of an odd side, the greatest that fits the lot, so its door, its newel
 * and its finial stand on its axis; what the lot has beyond is land, with a path from the door. Its
 * height is some three times its side: the more stages it has, the shorter its shaft, so a tower
 * grown by a floor keeps its foot and its door and rises by two.
 *
 * <p>It is drawn with its door to the north and turned to the side the seed gives it. It has no
 * beds: the recipe's are not asked of it. Its steps each draw from their own stream: the shaft's
 * height ({@link Phase#MASSING}), the side of the door ({@link Phase#FACADE}), the way the stair
 * winds ({@link Phase#STAIRS}), the bell and the bushes at its foot ({@link Phase#TRIM}); the
 * cells are then checked ({@link VoxelValidator}), the lookout included ({@link Anchor.Kind#LOOKOUT}).
 */
public final class WatchtowerGenerator implements StructureGenerator {

    public static final String TYPE = "watchtower";
    public static final int VERSION = 1;
    /** A shaft of five with a stair round a newel inside, and a ring for the gallery and the eaves. */
    public static final int MIN_SIZE = 7;
    public static final int MAX_SIZE = 11;
    public static final int MAX_FLOORS = 3;

    /** From this side on the shaft is set in by two: its foot is battered and the first stage jetties out over it. */
    static final int JETTY_FROM = 9;
    /** How high a stage of timber is, its floor included. */
    static final int STAGE = 4;
    /** How high the lookout's posts stand between its floor and the plate under the roof. */
    static final int OPEN = 4;
    /** The arrow slits in the shaft are this many levels apart. */
    private static final int SLITS_EVERY = 4;
    /** From this width of wall on the quoins are long and short; a narrower wall shows its corners alone. */
    private static final int LONG_QUOINS_FROM = 7;
    /** One cell of land in this many, along the foot of a battered shaft, grows a bush. */
    private static final int BUSH_IN = 4;

    /**
     * The tower in its own square of {@code side}: the shaft's walls in ring {@code shaftRing} (the
     * rings counted in from the edge), {@code shaft} levels of it over the ground, then {@code stages}
     * stages of timber, then the lookout.
     */
    record Massing(int side, int shaftRing, int shaft, int stages, boolean flat) {

        int centre() {
            return (side - 1) / 2;
        }

        /** The first ring inside the shaft, along which the stair winds. */
        int inner() {
            return shaftRing + 1;
        }

        boolean jettied() {
            return shaftRing > 1;
        }

        /** The level of stage {@code i}'s floor; the lookout's is the one past the last stage. */
        int floorOf(int stage) {
            return 1 + shaft + STAGE * stage;
        }

        int lookout() {
            return floorOf(stages);
        }

        /** The level of the plate the roof rests on, and of its eaves. */
        int eaves() {
            return lookout() + OPEN + 1;
        }

        int height() {
            return flat ? lookout() + 4 : eaves() + centre() + 3;
        }

        int ring(int u, int v) {
            return Math.min(Math.min(u, v), Math.min(side - 1 - u, side - 1 - v));
        }

        boolean corner(int u, int v) {
            int ring = ring(u, v);
            return (u == ring || u == side - 1 - ring) && (v == ring || v == side - 1 - ring);
        }

        /** The way from the cell towards the middle of the tower, across the side of its ring it lies on. */
        Facing inwards(int u, int v) {
            int ring = ring(u, v);
            return v == ring ? Facing.SOUTH : v == side - 1 - ring ? Facing.NORTH : u == ring ? Facing.EAST : Facing.WEST;
        }
    }

    private record Cell(int u, int v) {
    }

    /**
     * The grid seen from the tower's own square, with its door to the north: each cell set is turned
     * {@code turns} quarters clockwise and moved into the lot by {@code (ox, oz)}.
     */
    private record Canvas(Grid grid, int side, int ox, int oz, int turns) {

        void set(int u, int y, int v, Role role) {
            set(u, y, v, role, Facing.NORTH);
        }

        void set(int u, int y, int v, Role role, Facing facing) {
            var at = lot(u, v);
            grid.set(at[0], y, at[1], role, facing.rotated(turns));
        }

        int[] lot(int u, int v) {
            int x = u;
            int z = v;
            for (int turn = 0; turn < turns; turn++) {
                int turned = side - 1 - z;
                z = x;
                x = turned;
            }
            return new int[] {ox + x, oz + z};
        }
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public int version() {
        return VERSION;
    }

    @Override
    public int minSize() {
        return MIN_SIZE;
    }

    @Override
    public int maxSize() {
        return MAX_SIZE;
    }

    @Override
    public Outcome generate(StructureRecipe recipe) {
        if (!recipe.type().equals(TYPE) || recipe.version() != VERSION) {
            return new Outcome.Inviable(Phase.PROGRAM, "not a watchtower of version " + VERSION);
        }
        var palette = Palettes.find(recipe.palette());
        if (palette.isEmpty()) {
            return new Outcome.Inviable(Phase.PROGRAM, "no palette " + recipe.palette());
        }
        if (recipe.floors() > MAX_FLOORS) {
            return new Outcome.Inviable(Phase.PROGRAM, "a watchtower has 1 to " + MAX_FLOORS + " floors");
        }
        int narrow = Math.min(recipe.width(), recipe.depth());
        if (narrow < MIN_SIZE || Math.max(recipe.width(), recipe.depth()) > MAX_SIZE) {
            return new Outcome.Inviable(Phase.MASSING, "a watchtower is " + MIN_SIZE + " to " + MAX_SIZE + " a side");
        }
        int extra = Phase.MASSING.random(recipe.seed()).nextInt(3);
        int side = narrow % 2 == 1 ? narrow : narrow - 1;
        int stages = recipe.floors() - 1;
        // Some three times its side in all: each stage of timber is paid for by two levels of the shaft.
        int shaft = 2 * side - 5 + extra - 2 * stages;
        var massing = new Massing(side, side >= JETTY_FROM ? 2 : 1, shaft, stages, palette.get().flatRoofed());
        var front = Facing.values()[Phase.FACADE.random(recipe.seed()).nextInt(4)];
        boolean clockwise = Phase.STAIRS.random(recipe.seed()).nextInt(2) == 0;

        var grid = new Grid(recipe.width(), massing.height(), recipe.depth());
        var canvas = new Canvas(grid, side, (recipe.width() - side) / 2, (recipe.depth() - side) / 2, front.ordinal());
        draw(canvas, massing, clockwise, Phase.TRIM.random(recipe.seed()));
        path(grid, canvas.lot(massing.centre(), massing.shaftRing() - 1), front);

        var door = canvas.lot(massing.centre(), massing.shaftRing());
        var lookout = canvas.lot(massing.centre() - 1, 1);
        var anchors = List.of(new Anchor(Anchor.Kind.ENTRANCE, door[0], 1, door[1], front),
                new Anchor(Anchor.Kind.LOOKOUT, lookout[0], massing.lookout() + 1, lookout[1], front));
        var plan = new StructurePlan(recipe, grid, front, anchors);
        var flaws = VoxelValidator.check(plan, List.of(AgentProfile.VILLAGER, AgentProfile.PLAYER));
        return flaws.isEmpty() ? new Outcome.Built(plan) : new Outcome.Inviable(Phase.VOXEL, flaws.getFirst().toString());
    }

    private static void draw(Canvas canvas, Massing massing, boolean clockwise, SimRandom trim) {
        ground(canvas, massing);
        foot(canvas, massing, trim);
        shaft(canvas, massing);
        for (int stage = 0; stage < massing.stages(); stage++) {
            stage(canvas, massing, stage);
        }
        interior(canvas, massing, clockwise);
        gallery(canvas, massing);
        boolean bell = trim.nextInt(3) != 0;
        if (massing.flat()) {
            parapet(canvas, massing);
        } else {
            roof(canvas, massing);
        }
        if (bell) {
            canvas.set(massing.centre(), massing.lookout() + 1, massing.centre(), Role.BELL);
        }
    }

    /** The bottom layer: land all round, the footing under the walls and the foot, the floor inside. */
    private static void ground(Canvas canvas, Massing massing) {
        var grid = canvas.grid();
        for (int z = 0; z < grid.depth(); z++) {
            for (int x = 0; x < grid.width(); x++) {
                grid.set(x, 0, z, Role.GROUND);
            }
        }
        int side = massing.side();
        for (int v = 0; v < side; v++) {
            for (int u = 0; u < side; u++) {
                int ring = massing.ring(u, v);
                if (ring >= massing.inner()) {
                    canvas.set(u, 0, v, Role.FLOOR);
                } else if (ring >= massing.shaftRing() - 1) {
                    canvas.set(u, 0, v, Role.PLINTH);
                }
            }
        }
    }

    /**
     * The foot of the shaft, a ring wider than it: a course of masonry under a sloping course of
     * steps on a wide tower, the steps alone on a narrow one, slabs at the corners. It parts for the
     * door, with a lantern either side of the way in; bushes grow round a wide one.
     */
    private static void foot(Canvas canvas, Massing massing, SimRandom trim) {
        int ring = massing.shaftRing() - 1;
        int side = massing.side();
        int c = massing.centre();
        int slope = massing.jettied() ? 2 : 1;
        for (int v = 0; v < side; v++) {
            for (int u = 0; u < side; u++) {
                if (massing.ring(u, v) != ring) {
                    continue;
                }
                if (slope == 2) {
                    canvas.set(u, 1, v, Role.MASONRY);
                }
                if (massing.corner(u, v)) {
                    canvas.set(u, slope, v, Role.MASONRY_SLAB);
                } else {
                    canvas.set(u, slope, v, Role.MASONRY_STAIR, massing.inwards(u, v));
                }
            }
        }
        canvas.set(c, 0, ring, Role.PAVING);
        canvas.set(c, 1, ring, Role.CLEAR);
        canvas.set(c, 2, ring, Role.CLEAR);
        for (int u : new int[] {c - 1, c + 1}) {
            canvas.set(u, 1, ring, slope == 2 ? Role.MASONRY : Role.PARAPET);
            canvas.set(u, 2, ring, Role.LANTERN);
        }
        // Drawn for every cell of the edge, so the bushes of one tower do not move with its size.
        for (int v = 0; v < side; v++) {
            for (int u = 0; u < side; u++) {
                boolean bush = trim.nextInt(BUSH_IN) == 0;
                boolean byDoor = v == 0 && Math.abs(u - c) <= 1;
                if (bush && slope == 2 && massing.ring(u, v) == 0 && !massing.corner(u, v) && !byDoor) {
                    canvas.set(u, 1, v, Role.BUSH);
                }
            }
        }
    }

    /**
     * The shaft's walls: masonry with long-and-short quoins of dressed stone at the corners, a course
     * of dressed stone at the top, arrow slits up the middle of each side and the door, framed in
     * dressed stone, in the middle of the north one.
     */
    private static void shaft(Canvas canvas, Massing massing) {
        int ring = massing.shaftRing();
        int side = massing.side();
        int c = massing.centre();
        int top = massing.floorOf(0) - 1;
        for (int y = 1; y <= top; y++) {
            for (int v = 0; v < side; v++) {
                for (int u = 0; u < side; u++) {
                    if (massing.ring(u, v) != ring) {
                        continue;
                    }
                    boolean quoin = massing.corner(u, v);
                    // Long-and-short quoins where the wall is wide enough to show them: the stone beside the
                    // corner, on the north and south faces at odd levels and on the east and west ones at even.
                    boolean northOrSouth = v == ring || v == side - 1 - ring;
                    boolean byQuoin = side - 2 * ring >= LONG_QUOINS_FROM && (northOrSouth == (y % 2 == 1))
                            && (massing.corner(u + 1, v) && massing.ring(u + 1, v) == ring
                            || massing.corner(u - 1, v) && massing.ring(u - 1, v) == ring
                            || massing.corner(u, v + 1) && massing.ring(u, v + 1) == ring
                            || massing.corner(u, v - 1) && massing.ring(u, v - 1) == ring);
                    boolean middle = u == c || v == c;
                    boolean slit = middle && y % SLITS_EVERY == 0 && y <= top - 2 && (v != ring || y > STAGE);
                    Role role = quoin || y == top || byQuoin ? Role.DRESSED : slit ? Role.WINDOW : Role.MASONRY;
                    canvas.set(u, y, v, role, role == Role.WINDOW ? massing.inwards(u, v).rotated(2) : Facing.NORTH);
                }
            }
        }
        canvas.set(c, 1, ring, Role.DOOR_LOWER, Facing.SOUTH);
        canvas.set(c, 2, ring, Role.DOOR_UPPER, Facing.SOUTH);
        canvas.set(c, 3, ring, Role.DRESSED);
        for (int u : new int[] {c - 1, c + 1}) {
            canvas.set(u, 1, ring, Role.DRESSED);
            canvas.set(u, 2, ring, Role.DRESSED);
        }
    }

    /**
     * A stage of timber in ring one: corner posts, a beam at its floor, boards between with a window
     * in the middle of each side and shutters folded back beside it. The first jetties out over a
     * set-in shaft on corbels; over a narrow shaft it rests on a cornice of corbels and slabs instead.
     */
    private static void stage(Canvas canvas, Massing massing, int stage) {
        int side = massing.side();
        int c = massing.centre();
        int floor = massing.floorOf(stage);
        for (int v = 0; v < side; v++) {
            for (int u = 0; u < side; u++) {
                int ring = massing.ring(u, v);
                boolean corner = massing.corner(u, v);
                var out = massing.inwards(u, v).rotated(2);
                if (ring == 1) {
                    if (stage == 0 && massing.jettied() && !corner) {
                        canvas.set(u, floor - 1, v, Role.CORBEL, out.rotated(2));
                    }
                    canvas.set(u, floor, v, corner ? Role.POST : Role.BEAM);
                    for (int y = floor + 1; y < floor + STAGE; y++) {
                        boolean window = (u == c || v == c) && y == floor + 2;
                        canvas.set(u, y, v, corner ? Role.POST : window ? Role.WINDOW : Role.GABLE, out);
                    }
                } else if (ring == 0) {
                    if (stage == 0 && !massing.jettied()) {
                        if (!corner) {
                            canvas.set(u, floor - 1, v, Role.CORBEL, out.rotated(2));
                        }
                        canvas.set(u, floor, v, Role.MASONRY_SLAB);
                    }
                    boolean beside = Math.abs(u - c) == 1 && (v == 0 || v == side - 1)
                            || Math.abs(v - c) == 1 && (u == 0 || u == side - 1);
                    if (beside) {
                        canvas.set(u, floor + 2, v, Role.SHUTTER, out);
                    }
                } else if (ring == 2 && massing.jettied()) {
                    canvas.set(u, floor, v, Role.FLOOR);
                    for (int y = floor + 1; y < floor + STAGE; y++) {
                        canvas.set(u, y, v, Role.CLEAR);
                    }
                }
            }
        }
        if (massing.jettied()) {
            // A lantern in the far corner of the room, on the boards over the shaft's wall.
            canvas.set(side - 3, floor + 1, side - 3, Role.LANTERN);
        }
    }

    /**
     * Inside the shaft: a stair along the walls of its first inner ring, a step up at each cell,
     * from the cell inside the door round and round to the lookout; a newel in the middle and, in a
     * wide tower, an open well round it floored at each stage. Under the second step there is no
     * room to stand: it rests on a block of boards. The three cells of the lookout's floor over the
     * last steps are a hatch.
     */
    private static void interior(Canvas canvas, Massing massing, boolean clockwise) {
        int side = massing.side();
        int c = massing.centre();
        int inner = massing.inner();
        int lookout = massing.lookout();
        for (int v = inner; v < side - inner; v++) {
            for (int u = inner; u < side - inner; u++) {
                int ring = massing.ring(u, v);
                for (int y = 1; y < lookout; y++) {
                    boolean newel = ring == c;
                    boolean landing = ring > inner && isStageFloor(massing, y);
                    canvas.set(u, y, v, newel ? Role.POST : landing ? Role.FLOOR : Role.CLEAR);
                }
                canvas.set(u, lookout, v, Role.FLOOR);
            }
        }
        var round = round(side, inner, clockwise);
        int start = round.indexOf(new Cell(c, inner));
        for (int height = 1; height < lookout; height++) {
            var step = round.get(Math.floorMod(start + height, round.size()));
            var next = round.get(Math.floorMod(start + height + 1, round.size()));
            var up = facing(step, next);
            canvas.set(step.u(), height, step.v(), Role.STEP, up);
            // A board under each step joins it to the one before: the stair is one string, held where it
            // passes through a stage's room as well as along the shaft's walls. Under the first steps,
            // too low to stand under, the boards go down to the floor.
            for (int y = height - 1; y >= (height <= 3 ? 1 : height - 1); y--) {
                canvas.set(step.u(), y, step.v(), Role.FLOOR);
            }
            if (height >= lookout - 3) {
                canvas.set(step.u(), lookout, step.v(), Role.HATCH, up);
            }
        }
    }

    private static boolean isStageFloor(Massing massing, int y) {
        for (int stage = 0; stage < massing.stages(); stage++) {
            if (massing.floorOf(stage) == y) {
                return true;
            }
        }
        return false;
    }

    /** The cells of the ring {@code ring} of the square, in the order one walks round it. */
    private static List<Cell> round(int side, int ring, boolean clockwise) {
        var cells = new ArrayList<Cell>();
        int last = side - 1 - ring;
        for (int u = ring; u < last; u++) {
            cells.add(new Cell(u, ring));
        }
        for (int v = ring; v < last; v++) {
            cells.add(new Cell(last, v));
        }
        for (int u = last; u > ring; u--) {
            cells.add(new Cell(u, last));
        }
        for (int v = last; v > ring; v--) {
            cells.add(new Cell(ring, v));
        }
        return clockwise ? cells : cells.reversed();
    }

    private static Facing facing(Cell from, Cell to) {
        int du = Integer.signum(to.u() - from.u());
        int dv = Integer.signum(to.v() - from.v());
        for (var facing : Facing.values()) {
            if (facing.dx() == du && facing.dz() == dv) {
                return facing;
            }
        }
        throw new IllegalArgumentException("not beside each other: " + from + " " + to);
    }

    /**
     * The lookout's floor: boards over the whole top, jutting out over the edge on corbels (out by
     * two, on corbels doubled below, where nothing stands between a set-in shaft and the lookout).
     */
    private static void gallery(Canvas canvas, Massing massing) {
        int side = massing.side();
        int floor = massing.lookout();
        boolean wide = massing.jettied() && massing.stages() == 0;
        for (int v = 0; v < side; v++) {
            for (int u = 0; u < side; u++) {
                int ring = massing.ring(u, v);
                boolean corner = massing.corner(u, v);
                var in = massing.inwards(u, v);
                if (ring == 0) {
                    // The edge is a slab on the top of its cell: thinner than the floor, it shows the corbels under it.
                    canvas.set(u, floor, v, Role.LEDGE);
                    if (!corner) {
                        canvas.set(u, floor - 1, v, Role.CORBEL, in);
                    }
                } else if (ring < massing.inner()) {
                    canvas.set(u, floor, v, Role.FLOOR);
                    if (wide && ring == 1 && !corner) {
                        canvas.set(u, floor - 1, v, Role.CORBEL, in);
                        canvas.set(u, floor - 2, v, Role.CORBEL, in);
                    }
                }
            }
        }
    }

    /**
     * Over the lookout: a rail round the gallery's edge with a lantern on each corner, a post at
     * each corner of ring one (and in the middle of each side of a wide tower) under a plate, and a
     * pyramid roof stepping up from eaves over the rail, one ring a level, boarded underneath, to a
     * cap at the top with a finial over it.
     */
    private static void roof(Canvas canvas, Massing massing) {
        int side = massing.side();
        int c = massing.centre();
        int floor = massing.lookout();
        int eaves = massing.eaves();
        for (int v = 0; v < side; v++) {
            for (int u = 0; u < side; u++) {
                int ring = massing.ring(u, v);
                boolean corner = massing.corner(u, v);
                if (ring == 0) {
                    canvas.set(u, floor + 1, v, Role.RAIL);
                    if (corner) {
                        canvas.set(u, floor + 2, v, Role.LANTERN);
                    }
                } else if (ring == 1) {
                    boolean post = corner || side > JETTY_FROM && (u == c || v == c);
                    for (int y = floor + 1; y < eaves; y++) {
                        canvas.set(u, y, v, post ? Role.POST : Role.CLEAR);
                    }
                    canvas.set(u, eaves, v, Role.BEAM);
                } else {
                    for (int y = floor + 1; y < eaves + ring - 1; y++) {
                        canvas.set(u, y, v, Role.CLEAR);
                    }
                    canvas.set(u, eaves + ring - 1, v, Role.GABLE);
                }
                int y = eaves + ring;
                if (ring == c) {
                    canvas.set(u, y, v, Role.RIDGE);
                } else {
                    canvas.set(u, y, v, Role.ROOF, massing.inwards(u, v));
                }
            }
        }
        canvas.set(c, eaves + c + 1, c, Role.POST);
        canvas.set(c, eaves + c + 2, c, Role.LANTERN);
    }

    /** Where it never rains, the lookout is a terrace behind a parapet, merlons at every other cell and the corners. */
    private static void parapet(Canvas canvas, Massing massing) {
        int side = massing.side();
        int floor = massing.lookout();
        for (int v = 0; v < side; v++) {
            for (int u = 0; u < side; u++) {
                if (massing.ring(u, v) != 0) {
                    continue;
                }
                canvas.set(u, floor + 1, v, Role.PARAPET);
                boolean corner = massing.corner(u, v);
                if (corner || (u + v) % 2 == 0) {
                    canvas.set(u, floor + 2, v, Role.PARAPET);
                }
                if (corner) {
                    canvas.set(u, floor + 3, v, Role.LANTERN);
                }
            }
        }
    }

    /** A path of paving from the cell before the door out to the edge of the lot. */
    private static void path(Grid grid, int[] start, Facing front) {
        int x = start[0];
        int z = start[1];
        while (grid.holds(x, 0, z)) {
            if (grid.role(x, 0, z) == Role.GROUND) {
                grid.set(x, 0, z, Role.PAVING);
            }
            x += front.dx();
            z += front.dz();
        }
    }
}
