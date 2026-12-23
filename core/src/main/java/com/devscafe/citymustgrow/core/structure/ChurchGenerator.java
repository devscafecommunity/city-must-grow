package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.core.building.Facing;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import java.util.ArrayList;
import java.util.List;

/**
 * A church, which grows into a cathedral. The recipe's floors are its grade:
 *
 * <ol>
 *   <li>a chapel: one nave under a steep gable roof, a bell-cote with its bell on the front gable, a
 *       small porch before the door, tall windows of stained glass between buttresses and, where it
 *       is long enough, an apse at the far end;</li>
 *   <li>a parish church: a nave and two lower aisles under lean-to roofs, the nave's own windows (the
 *       clerestory) over them, a square bell tower before the nave with the door in its foot, a
 *       belfry and a spire, buttresses along the aisles and an apse;</li>
 *   <li>a cathedral: the same on a cross, transepts reaching out past the aisles, twin towers at the
 *       west front over a portal and a rose window, flying buttresses with pinnacles over the
 *       aisles, a choir and an apse beyond the crossing.</li>
 * </ol>
 *
 * <p>Every roof overhangs: eaves at its sides, a verge past its gable ends. Inside, an aisle runs
 * clear from the door to the sanctuary, between pews, to the altar; lanterns light it.
 *
 * <p>The church is drawn with its nave running north to south and its door in the north gable,
 * then turned: mirrored so its door is in the south one where the seed says so, and flipped on its
 * diagonal where the lot is wider than deep, so the nave runs along the lot's longer side. A lot
 * larger than the grade asks for keeps the church in its middle, a path leading to its door, so a
 * chapel can stand where a cathedral will.
 *
 * <p>As the house, it is decided step by step, each from its own random stream: the massing (the
 * walls' heights, the apse) from {@link Phase#MASSING}, the side of the door from
 * {@link Phase#FACADE}, the dressing (the rose, the flèche) from {@link Phase#TRIM}; then checked
 * by the {@link VoxelValidator}.
 */
public final class ChurchGenerator implements StructureGenerator {

    public static final String TYPE = "church";
    public static final int VERSION = 3;
    public static final int MIN_SIZE = 7;
    public static final int MAX_SIZE = 41;
    public static final int MAX_GRADE = 3;

    /** How many rows a bay takes, buttress to buttress, as near as the nave's length allows. */
    static final int BAY = 4;
    /** Higher than any church goes: the grid is cut down to what was built. */
    private static final int TALLEST = 96;
    /** A lantern lights this far along a nave; the next stands no farther. */
    private static final int LIGHT_EVERY = 8;

    /** The rise of a chapel's roof, step by step from the eaves: steep, as the rain and snow want it. */
    private static final int[] STEEP = {2};
    /** The rise of a nave's roof under a tower: two up, one up, a pitch between steep and square. */
    private static final int[] NAVE = {2, 1};
    /** A lean-to's rise, an aisle's or an apse's: one up for one across. */
    private static final int[] LEAN = {1};
    /** A spire's rise: a needle over the belfry. */
    private static final int[] SPIRE = {2, 3, 4};
    /** A stone spire's rise, its steps held by solid stone under them: steeper still. */
    private static final int[] NEEDLE = {3, 4, 4, 5};

    private static final int NORTH = 1;
    private static final int SOUTH = 2;
    private static final int WEST = 4;
    private static final int EAST = 8;
    private static final int ALL = NORTH | SOUTH | WEST | EAST;

    /** What a church is at each grade and the footprint each takes: the span across, the length along the nave. */
    enum Grade {
        CHAPEL(7, 11, 11, 21),
        PARISH(15, 21, 19, 33),
        CATHEDRAL(21, 27, 29, 41);

        final int minSpan;
        final int maxSpan;
        final int minLength;
        final int maxLength;

        Grade(int minSpan, int maxSpan, int minLength, int maxLength) {
            this.minSpan = minSpan;
            this.maxSpan = maxSpan;
            this.minLength = minLength;
            this.maxLength = maxLength;
        }

        static Grade of(int floors) {
            return values()[floors - 1];
        }

        /**
         * The shortest church of this span: a parish church's tower and two bays of nave and its
         * apse; a cathedral's towers, two bays, the crossing (as wide as the nave) and the choir.
         */
        int minLength(int span) {
            return switch (this) {
                case CHAPEL -> minLength;
                case PARISH -> Math.max(minLength, parishTower(span) + 14);
                case CATHEDRAL -> Math.max(minLength, span + 7);
            };
        }
    }

    /**
     * A box of walls under its own roof: walls {@code x0..x1} by {@code z0..z1} as high as
     * {@code wall}, and over them a roof sloping up from each side in {@code slopes} (a gable roof
     * slopes from two sides and has gable walls at the others, a lean-to from one, a hip or a spire
     * from three or four), rising by {@code steps} from its eaves. Its roof overhangs it by one all
     * round where nothing else stands. A {@code strong} box, a tower, keeps its cells against every
     * other: no other box's room or wall goes into it.
     */
    private record Volume(int x0, int x1, int z0, int z1, int wall, int[] steps, int slopes, boolean strong,
                          Role roof, Role ridge, Role fill) {

        Volume(int x0, int x1, int z0, int z1, int wall, int[] steps, int slopes, boolean strong, Role roof, Role ridge) {
            this(x0, x1, z0, z1, wall, steps, slopes, strong, roof, ridge, roof);
        }

        /** The block of the roof at level {@code y} over the column: its step on top, what fills under the step below. */
        Role shingle(int x, int y, int z) {
            return ridge(x, z) ? ridge : y == top(x, z) ? roof : fill;
        }

        boolean body(int x, int z) {
            return x >= x0 && x <= x1 && z >= z0 && z <= z1;
        }

        boolean inner(int x, int z) {
            return x > x0 && x < x1 && z > z0 && z < z1;
        }

        boolean rim(int x, int z) {
            return body(x, z) && !inner(x, z);
        }

        /**
         * Whether the column is in the overhang: the eaves past the sides the roof slopes down to,
         * the verge past its gable ends; none past the high side of a lean-to, which leans on a wall.
         */
        boolean ring(int x, int z) {
            if (body(x, z) || x < x0 - 1 || x > x1 + 1 || z < z0 - 1 || z > z1 + 1) {
                return false;
            }
            return !(z < z0 && high(NORTH, SOUTH) || z > z1 && high(SOUTH, NORTH) || x < x0 && high(WEST, EAST)
                    || x > x1 && high(EAST, WEST));
        }

        /** Whether the side is a lean-to's high one: the roof does not slope to it but does from the side across. */
        private boolean high(int side, int across) {
            return !slopes(side) && slopes(across);
        }

        boolean slopes(int side) {
            return (slopes & side) != 0;
        }

        /** Whether the column is in a wall the roof does not slope down to: a gable wall. */
        boolean gableEnd(int x, int z) {
            return (z == z0 && !slopes(NORTH)) || (z == z1 && !slopes(SOUTH)) || (x == x0 && !slopes(WEST))
                    || (x == x1 && !slopes(EAST));
        }

        private int[] reach(int x, int z) {
            return new int[] {Math.max(0, z - z0 + 1), Math.max(0, z1 - z + 1), Math.max(0, x - x0 + 1),
                    Math.max(0, x1 - x + 1)};
        }

        /** How far into the roof the column is, counted from the eaves (0): the steps up it has climbed. */
        int in(int x, int z) {
            var reach = reach(x, z);
            int in = Integer.MAX_VALUE;
            for (int side = 0; side < 4; side++) {
                if (slopes(1 << side)) {
                    in = Math.min(in, reach[side]);
                }
            }
            return in;
        }

        private int rise(int in) {
            int rise = 0;
            for (int step = 0; step < in; step++) {
                rise += steps[Math.min(step, steps.length - 1)];
            }
            return rise;
        }

        /** The level of the roof's top over the column: on the ridge one block over the slopes' last steps. */
        int top(int x, int z) {
            return ridge(x, z) ? lo(x, z) : wall + rise(in(x, z));
        }

        /** The level of the roof's lowest block over the column: the eaves hang by the walls' top. */
        int lo(int x, int z) {
            int in = in(x, z);
            return in == 0 ? wall : wall + rise(in - 1) + 1;
        }

        /** Whether the column is the roof's ridge: the slopes from two opposite sides meet on it. */
        boolean ridge(int x, int z) {
            var reach = reach(x, z);
            int in = in(x, z);
            return (slopes(WEST) && slopes(EAST) && reach[2] == in && reach[3] == in)
                    || (slopes(NORTH) && slopes(SOUTH) && reach[0] == in && reach[1] == in);
        }

        /** The way up the roof over the column: away from the nearest side it slopes down to. */
        Facing up(int x, int z) {
            var reach = reach(x, z);
            int in = in(x, z);
            if (slopes(WEST) && reach[2] == in) {
                return Facing.EAST;
            }
            if (slopes(EAST) && reach[3] == in) {
                return Facing.WEST;
            }
            if (slopes(NORTH) && reach[0] == in) {
                return Facing.SOUTH;
            }
            return Facing.NORTH;
        }

        int centreX() {
            return (x0 + x1) / 2;
        }

        int centreZ() {
            return (z0 + z1) / 2;
        }
    }

    /**
     * The church being drawn, its door in the north: the boxes it is made of, the cells they give,
     * which of those are its rooms (inside, to be kept clear) and where its lights are.
     */
    private static final class Draft {

        final int width;
        final int depth;
        final Grid grid;
        final List<Volume> volumes = new ArrayList<>();
        final boolean[] interior;
        final List<int[]> lights = new ArrayList<>();
        int doorX;
        int doorZ;

        Draft(int width, int depth) {
            this.width = width;
            this.depth = depth;
            this.grid = new Grid(width, TALLEST, depth);
            this.interior = new boolean[grid.size()];
        }

        Volume add(Volume volume) {
            volumes.add(volume);
            return volume;
        }

        boolean is(int x, int y, int z, Role role) {
            return grid.holds(x, y, z) && grid.role(x, y, z) == role;
        }

        /** Whether nothing is drawn at the cell and it is not inside: the open air. */
        boolean empty(int x, int y, int z) {
            return grid.holds(x, y, z) && grid.role(x, y, z) == Role.OUTSIDE && !interior[grid.index(x, y, z)];
        }

        /** Whether the cell is part of the walls' masonry, plain or dressed: where an opening may be cut. */
        boolean stone(int x, int y, int z) {
            return is(x, y, z, Role.MASONRY) || is(x, y, z, Role.DRESSED);
        }

        void put(int x, int y, int z, Role role, Facing facing) {
            if (grid.holds(x, y, z)) {
                grid.set(x, y, z, role, facing);
                interior[grid.index(x, y, z)] = false;
            }
        }

        void put(int x, int y, int z, Role role) {
            put(x, y, z, role, Facing.NORTH);
        }

        /** Puts the cell only in the open air: what dresses the church never takes the place of its body. */
        boolean add(int x, int y, int z, Role role, Facing facing) {
            if (!empty(x, y, z)) {
                return false;
            }
            put(x, y, z, role, facing);
            return true;
        }

        boolean add(int x, int y, int z, Role role) {
            return add(x, y, z, role, Facing.NORTH);
        }

        private Volume strongAt(int x, int z) {
            for (var volume : volumes) {
                if (volume.strong() && volume.body(x, z)) {
                    return volume;
                }
            }
            return null;
        }

        /**
         * Whether the column stands right before a face of a tower, where no lower roof may stick out
         * against it. By the tower's corner an eave runs on to it: a lower roof ends against the tower,
         * never one short of it (no roof ends flush with its wall).
         */
        private boolean facesStrong(int x, int z, boolean eave) {
            for (var volume : volumes) {
                if (!volume.strong()) {
                    continue;
                }
                boolean alongX = x >= volume.x0() && x <= volume.x1() && (z == volume.z0() - 1 || z == volume.z1() + 1);
                boolean alongZ = z >= volume.z0() && z <= volume.z1() && (x == volume.x0() - 1 || x == volume.x1() + 1);
                if (alongX || alongZ) {
                    return true;
                }
            }
            return false;
        }

        /** Whether the volume owns the column: a tower owns its own; the others all but the towers'. */
        private boolean owns(Volume volume, int x, int z) {
            return x >= 0 && x < width && z >= 0 && z < depth && (volume.strong() || strongAt(x, z) == null);
        }

        /**
         * Raises the boxes: their rooms, joined where they meet; their walls where a room ends; the
         * gable walls; over each column the highest roof standing on it, run down beside its
         * neighbours' tops so no gap is left between two roofs and each step holds on to the next
         * (a spire has no gable to rest its steps on); then the overhangs, wherever the air is free.
         */
        void raise() {
            var dominant = new Volume[width * depth];
            for (int z = 0; z < depth; z++) {
                for (int x = 0; x < width; x++) {
                    var best = strongAt(x, z);
                    if (best == null) {
                        for (var volume : volumes) {
                            if (volume.body(x, z) && (best == null || volume.top(x, z) > best.top(x, z))) {
                                best = volume;
                            }
                        }
                    }
                    dominant[z * width + x] = best;
                }
            }
            for (var volume : volumes) {
                for (int z = volume.z0() + 1; z < volume.z1(); z++) {
                    for (int x = volume.x0() + 1; x < volume.x1(); x++) {
                        if (owns(volume, x, z)) {
                            for (int y = 1; y < volume.lo(x, z); y++) {
                                interior[grid.index(x, y, z)] = true;
                            }
                        }
                    }
                }
            }
            for (var volume : volumes) {
                for (int z = volume.z0(); z <= volume.z1(); z++) {
                    for (int x = volume.x0(); x <= volume.x1(); x++) {
                        if (!volume.rim(x, z) || !owns(volume, x, z)) {
                            continue;
                        }
                        for (int y = 1; y <= volume.wall(); y++) {
                            add(x, y, z, Role.MASONRY);
                        }
                        if (volume.gableEnd(x, z) && dominant[z * width + x] == volume) {
                            for (int y = volume.wall() + 1; y < volume.lo(x, z); y++) {
                                add(x, y, z, Role.MASONRY);
                            }
                        }
                    }
                }
            }
            for (int z = 0; z < depth; z++) {
                for (int x = 0; x < width; x++) {
                    var volume = dominant[z * width + x];
                    if (volume == null) {
                        continue;
                    }
                    int low = volume.lo(x, z);
                    for (var side : Facing.values()) {
                        int nx = x + side.dx();
                        int nz = z + side.dz();
                        if (nx >= 0 && nx < width && nz >= 0 && nz < depth && dominant[nz * width + nx] != null) {
                            // Down to the neighbour's top, not just over it: the two hold on to each other.
                            low = Math.min(low, dominant[nz * width + nx].top(nx, nz));
                        }
                    }
                    shingle(volume, x, z, Math.max(1, low), true);
                }
            }
            for (var volume : volumes) {
                for (int z = volume.z0() - 1; z <= volume.z1() + 1; z++) {
                    for (int x = volume.x0() - 1; x <= volume.x1() + 1; x++) {
                        if (volume.ring(x, z) && grid.holds(x, 0, z)
                                && (volume.strong() || !facesStrong(x, z, volume.in(x, z) == 0))) {
                            shingle(volume, x, z, volume.lo(x, z), false);
                        }
                    }
                }
            }
        }

        /** Lays the roof's blocks over a column, from {@code low} to its top, into the room under it if {@code over}. */
        private void shingle(Volume volume, int x, int z, int low, boolean over) {
            var up = volume.up(x, z);
            for (int y = low; y <= volume.top(x, z); y++) {
                if (grid.role(x, y, z) == Role.OUTSIDE && (over || !interior[grid.index(x, y, z)])) {
                    put(x, y, z, volume.shingle(x, y, z), up);
                }
            }
        }

        /**
         * A roof with no walls under it (a porch's, a portal's hood), laid only in the open air:
         * its box's columns and its overhang.
         */
        void canopy(Volume volume) {
            for (int z = volume.z0() - 1; z <= volume.z1() + 1; z++) {
                for (int x = volume.x0() - 1; x <= volume.x1() + 1; x++) {
                    if (!grid.holds(x, 0, z) || !(volume.body(x, z) || volume.ring(x, z))) {
                        continue;
                    }
                    for (int y = volume.lo(x, z); y <= volume.top(x, z); y++) {
                        add(x, y, z, volume.shingle(x, y, z), volume.up(x, z));
                    }
                }
            }
        }

        /**
         * Dresses the masonry: a course of dressed stone at the foot of every wall and along its top,
         * and dressed quoins up every corner of a box.
         */
        void dress() {
            for (var volume : volumes) {
                for (int z = volume.z0(); z <= volume.z1(); z++) {
                    for (int x = volume.x0(); x <= volume.x1(); x++) {
                        if (!volume.rim(x, z)) {
                            continue;
                        }
                        boolean corner = (x == volume.x0() || x == volume.x1()) && (z == volume.z0() || z == volume.z1());
                        for (int y = 1; y <= volume.wall(); y++) {
                            if (is(x, y, z, Role.MASONRY) && (corner || y == 1 || y == volume.wall())) {
                                put(x, y, z, Role.DRESSED);
                            }
                        }
                    }
                }
            }
        }

        /** A tall window of stained glass from {@code low} to {@code high}, under a dressed head and a drip-mould. */
        void lancet(int x, int z, int low, int high, Facing out) {
            for (int y = low; y <= high; y++) {
                if (stone(x, y, z)) {
                    put(x, y, z, Role.STAINED, out);
                }
            }
            if (is(x, high + 1, z, Role.MASONRY)) {
                put(x, high + 1, z, Role.DRESSED);
            }
            add(x + out.dx(), high + 1, z + out.dz(), Role.CORBEL, out.rotated(2));
        }

        /** A round window of stained glass in a wall facing {@code out}, ringed with dressed stone. */
        void rose(int x, int y, int z, int radius, Facing out, int from, int to) {
            var across = out.rotated(1);
            for (int v = -radius - 1; v <= radius + 1; v++) {
                for (int u = -radius - 1; u <= radius + 1; u++) {
                    int cx = x + across.dx() * u;
                    int cz = z + across.dz() * u;
                    int along = across.dx() != 0 ? cx : cz;
                    int far = u * u + v * v;
                    if (along < from || along > to || !stone(cx, y + v, cz)) {
                        continue;
                    }
                    if (far <= radius * radius + 1) {
                        put(cx, y + v, cz, Role.STAINED, out);
                    } else if (far <= (radius + 1) * (radius + 1) + 1) {
                        put(cx, y + v, cz, Role.DRESSED);
                    }
                }
            }
        }

        /** A buttress against a wall: a pier of masonry stepping in towards the wall at its top. */
        void buttress(int x, int z, int height, Facing toWall) {
            if (!empty(x, 1, z)) {
                return;
            }
            for (int y = 1; y < height; y++) {
                add(x, y, z, Role.MASONRY);
            }
            add(x, height, z, Role.MASONRY_STAIR, toWall);
        }

        /** The door's two halves, opening inwards from {@code front}. */
        void door(int x, int z, Facing front) {
            put(x, 1, z, Role.DOOR_LOWER, front.rotated(2));
            put(x, 2, z, Role.DOOR_UPPER, front.rotated(2));
        }

        /** A lantern on the floor, in a free cell of a room. */
        void lantern(int x, int z) {
            if (is(x, 1, z, Role.CLEAR) && grid.role(x, 0, z).solid()) {
                put(x, 1, z, Role.LANTERN);
                lights.add(new int[] {x, 1, z});
            }
        }

        /** Pews across the rows, both sides of the aisle at {@code aisle}, facing the altar in the south. */
        void pews(int x0, int x1, int aisle, int from, int to) {
            for (int z = from; z <= to; z += 2) {
                for (int x = x0; x <= x1; x++) {
                    if (x != aisle && is(x, 1, z, Role.CLEAR)) {
                        put(x, 1, z, Role.STEP, Facing.NORTH);
                    }
                }
            }
        }

        /**
         * The sanctuary: its floor raised by a slab from row {@code from} to the far end of the room,
         * and the altar against its end wall, with a lantern on it.
         */
        void sanctuary(int x0, int x1, int from, int altarZ, int altarHalf, int aisle) {
            for (int z = from; z <= altarZ; z++) {
                for (int x = x0; x <= x1; x++) {
                    if (is(x, 1, z, Role.CLEAR)) {
                        put(x, 1, z, Role.MASONRY_SLAB);
                    }
                }
            }
            for (int x = aisle - altarHalf; x <= aisle + altarHalf; x++) {
                put(x, 1, altarZ, Role.DRESSED);
            }
            for (int x = aisle - altarHalf; x <= aisle + altarHalf; x += Math.max(1, 2 * altarHalf)) {
                put(x, 2, altarZ, Role.LANTERN);
                lights.add(new int[] {x, 2, altarZ});
            }
        }

        /** Lanterns along a room's side at {@code x}, from the row {@code from} to {@code to}, the first by the door. */
        void lanterns(int x, int from, int to) {
            for (int z = from; z <= to; z += LIGHT_EVERY) {
                lantern(x, z);
            }
        }

        /** Writes the rooms clear and the bottom layer: the floor under the rooms, a footing under the rest, land around. */
        void settle() {
            for (int y = 1; y < grid.height(); y++) {
                for (int z = 0; z < depth; z++) {
                    for (int x = 0; x < width; x++) {
                        if (interior[grid.index(x, y, z)] && grid.role(x, y, z) == Role.OUTSIDE) {
                            grid.set(x, y, z, Role.CLEAR);
                        }
                    }
                }
            }
            for (int z = 0; z < depth; z++) {
                for (int x = 0; x < width; x++) {
                    if (grid.role(x, 0, z) != Role.OUTSIDE) {
                        continue;
                    }
                    var above = grid.role(x, 1, z);
                    grid.set(x, 0, z, interior[grid.index(x, 1, z)] ? Role.FLOOR
                            : above.solid() && above != Role.BUSH ? Role.PLINTH : Role.GROUND);
                }
            }
        }

        /** The height of what was built: the grid is cut down to it. */
        int height() {
            for (int y = grid.height() - 1; y >= 0; y--) {
                for (int z = 0; z < depth; z++) {
                    for (int x = 0; x < width; x++) {
                        if (grid.role(x, y, z) != Role.OUTSIDE) {
                            return y + 1;
                        }
                    }
                }
            }
            return 1;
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
            return new Outcome.Inviable(Phase.PROGRAM, "not a church of version " + VERSION);
        }
        if (Palettes.find(recipe.palette()).isEmpty()) {
            return new Outcome.Inviable(Phase.PROGRAM, "no palette " + recipe.palette());
        }
        if (recipe.floors() > MAX_GRADE || recipe.beds() != 0) {
            return new Outcome.Inviable(Phase.PROGRAM, "a church is of grade 1 to " + MAX_GRADE + " (chapel, parish church,"
                    + " cathedral) and has no beds");
        }
        var grade = Grade.of(recipe.floors());
        var mass = Phase.MASSING.random(recipe.seed());
        // The nave runs along the lot's longer side; a square lot takes either.
        boolean flipped = recipe.width() > recipe.depth() || (recipe.width() == recipe.depth() && mass.nextInt(2) == 1);
        int span = flipped ? recipe.depth() : recipe.width();
        int length = flipped ? recipe.width() : recipe.depth();
        if (Math.max(span, length) > MAX_SIZE) {
            return new Outcome.Inviable(Phase.MASSING, "a church's lot is at most " + MAX_SIZE + " a side");
        }
        // A church is symmetric about its aisle: it takes an odd span, the lot's last column left to the land.
        int used = Math.min(span, grade.maxSpan);
        used -= 1 - used % 2;
        int long_ = Math.min(length, grade.maxLength);
        if (used < grade.minSpan || long_ < grade.minLength(used)) {
            return new Outcome.Inviable(Phase.MASSING, "a " + grade.name().toLowerCase(java.util.Locale.ROOT) + " needs a lot of "
                    + grade.minSpan + " by " + grade.minLength(Math.max(used, grade.minSpan)) + " at least");
        }
        var trim = Phase.TRIM.random(recipe.seed());
        var draft = switch (grade) {
            case CHAPEL -> chapel(used, long_, mass, trim);
            case PARISH -> parish(used, long_, mass, trim);
            case CATHEDRAL -> cathedral(used, long_, mass, trim);
        };
        boolean south = Phase.FACADE.random(recipe.seed()).nextInt(2) == 1;
        return check(recipe, lot(draft, span, length), flipped, south);
    }

    /** The church set in the middle of its lot, a path from the lot's edge to its door. */
    private static Placed lot(Draft draft, int span, int length) {
        int height = draft.height();
        int ox = (span - draft.width) / 2;
        int oz = (length - draft.depth) / 2;
        var grid = new Grid(span, height, length);
        for (int y = 0; y < height; y++) {
            for (int z = 0; z < draft.depth; z++) {
                for (int x = 0; x < draft.width; x++) {
                    grid.set(x + ox, y, z + oz, draft.grid.role(x, y, z), draft.grid.facing(x, y, z));
                }
            }
        }
        for (int z = 0; z < length; z++) {
            for (int x = 0; x < span; x++) {
                if (grid.role(x, 0, z) == Role.OUTSIDE) {
                    grid.set(x, 0, z, Role.GROUND);
                }
            }
        }
        int doorX = draft.doorX + ox;
        for (int z = 0; z < draft.doorZ + oz; z++) {
            if (grid.role(doorX, 0, z) == Role.GROUND) {
                grid.set(doorX, 0, z, Role.PAVING);
            }
        }
        var lights = draft.lights.stream().map(light -> new int[] {light[0] + ox, light[1], light[2] + oz}).toList();
        return new Placed(grid, doorX, draft.doorZ + oz, lights);
    }

    private record Placed(Grid grid, int doorX, int doorZ, List<int[]> lights) {
    }

    /** Turns the church as the recipe has it, anchors its door and lights, and checks it. */
    private static Outcome check(StructureRecipe recipe, Placed placed, boolean flipped, boolean south) {
        var grid = south ? mirrored(placed.grid()) : placed.grid();
        int depth = grid.depth();
        var front = south ? Facing.SOUTH : Facing.NORTH;
        var anchors = new ArrayList<Anchor>();
        anchors.add(new Anchor(Anchor.Kind.ENTRANCE, placed.doorX(), 1,
                south ? depth - 1 - placed.doorZ() : placed.doorZ(), front));
        for (var light : placed.lights()) {
            anchors.add(new Anchor(Anchor.Kind.LIGHT, light[0], light[1], south ? depth - 1 - light[2] : light[2],
                    Facing.NORTH));
        }
        var plan = flipped
                ? new StructurePlan(recipe, grid.transposed(), Grid.transposed(front),
                        anchors.stream().map(Anchor::transposed).toList())
                : new StructurePlan(recipe, grid, front, anchors);
        var flaws = VoxelValidator.check(plan, List.of(AgentProfile.VILLAGER, AgentProfile.PLAYER));
        if (!flaws.isEmpty()) {
            return new Outcome.Inviable(Phase.VOXEL, flaws.getFirst().toString());
        }
        // Sound as it stands; then what furnishes its rooms, which leaves it so.
        return new Outcome.Built(Furnishing.furnish(plan, Furnishing.Use.CHURCH, Phase.FURNISHING.random(recipe.seed())));
    }

    /** The grid mirrored north to south, its facings with it. */
    private static Grid mirrored(Grid grid) {
        var turned = new Grid(grid.width(), grid.height(), grid.depth());
        for (int y = 0; y < grid.height(); y++) {
            for (int z = 0; z < grid.depth(); z++) {
                for (int x = 0; x < grid.width(); x++) {
                    var facing = grid.facing(x, y, z);
                    turned.set(x, y, grid.depth() - 1 - z, grid.role(x, y, z),
                            facing.dz() != 0 ? facing.rotated(2) : facing);
                }
            }
        }
        return turned;
    }

    /**
     * The rows of a stretch of wall between two of its ends where buttresses stand: the ends and
     * about every {@link #BAY} between.
     */
    static List<Integer> bays(int from, int to) {
        int rows = to - from;
        int count = Math.max(1, Math.round(rows / (float) BAY));
        var bays = new ArrayList<Integer>();
        for (int bay = 0; bay <= count; bay++) {
            bays.add(from + (bay * rows + count / 2) / count);
        }
        return bays;
    }

    /** The rows of the windows between buttresses: the middle of each bay, two of them where the middle is two rows. */
    static List<Integer> windows(List<Integer> bays) {
        var windows = new ArrayList<Integer>();
        for (int bay = 0; bay + 1 < bays.size(); bay++) {
            int from = bays.get(bay);
            int gap = bays.get(bay + 1) - from;
            if (gap < 2) {
                continue;
            }
            windows.add(from + gap / 2);
            if (gap % 2 == 1) {
                windows.add(from + gap / 2 + 1);
            }
        }
        return List.copyOf(windows);
    }

    private static int parishAisle(int span) {
        return span <= 17 ? 2 : 3;
    }

    /** The side of a parish church's tower: five, or seven before a wide nave. */
    private static int parishTower(int span) {
        int nave = span - 2 * (2 + parishAisle(span));
        return nave <= 9 ? 5 : 7;
    }

    /**
     * The chapel: a nave of {@code span} by {@code length} (its eaves and its verges in it), a
     * steep gable roof, a porch before the door, a bell-cote over it and an apse where it is long.
     */
    private static Draft chapel(int span, int length, SimRandom mass, SimRandom trim) {
        var draft = new Draft(span, length);
        int c = span / 2;
        int wall = 6 + mass.nextInt(2) + (span >= 11 ? 1 : 0);
        boolean wantsApse = mass.nextInt(3) != 0;
        boolean apse = wantsApse && length >= 15;
        int front = 2;
        int back = apse ? length - 5 : length - 2;
        int west = 1;
        int east = span - 2;
        var nave = draft.add(new Volume(west, east, front, back, wall, STEEP, WEST | EAST, false, Role.ROOF, Role.RIDGE));
        int half = span >= 9 ? 2 : 1;
        if (apse) {
            draft.add(new Volume(c - half, c + half, back - 1, length - 2, wall - 1, STEEP, WEST | EAST | SOUTH, false,
                    Role.ROOF, Role.RIDGE));
        }
        // Buttresses first, so the eaves pass over them.
        var bays = bays(front, back);
        for (int z : bays) {
            draft.buttress(west - 1, z, wall - 2, Facing.EAST);
            draft.buttress(east + 1, z, wall - 2, Facing.WEST);
        }
        draft.raise();
        draft.dress();
        for (int z : windows(bays)) {
            draft.lancet(west, z, 2, wall - 1, Facing.WEST);
            draft.lancet(east, z, 2, wall - 1, Facing.EAST);
        }
        if (apse) {
            draft.lancet(c, length - 2, 2, wall - 2, Facing.SOUTH);
            draft.lancet(c - half, back + 1, 2, wall - 2, Facing.WEST);
            draft.lancet(c + half, back + 1, 2, wall - 2, Facing.EAST);
        } else {
            draft.lancet(c, back, 2, wall, Facing.SOUTH);
        }
        // The front: the door in a dressed frame, a porch roofed before it, a window in the gable above.
        draft.door(c, front, Facing.NORTH);
        draft.doorX = c;
        draft.doorZ = front;
        for (int y = 1; y <= 3; y++) {
            for (int x : new int[] {c - 1, c + 1}) {
                if (draft.stone(x, y, front)) {
                    draft.put(x, y, front, Role.DRESSED);
                }
            }
        }
        draft.put(c, 3, front, Role.DRESSED);
        for (int x : new int[] {c - 1, c + 1}) {
            for (int y = 1; y <= 3; y++) {
                draft.add(x, y, 0, Role.PARAPET);
            }
        }
        draft.canopy(new Volume(c - 1, c + 1, 0, front - 1, 3, LEAN, WEST | EAST, false, Role.ROOF, Role.RIDGE));
        for (int z = 0; z < front; z++) {
            for (int x = c - 1; x <= c + 1; x++) {
                draft.put(x, 0, z, Role.PAVING);
            }
        }
        boolean rose = trim.nextInt(2) == 0 && span >= 9;
        if (rose) {
            draft.rose(c, wall + 3, front, 1, Facing.NORTH, 0, span - 1);
        } else {
            draft.lancet(c, front, wall + 1, wall + 3, Facing.NORTH);
        }
        belfryCote(draft, nave, c, front);
        // Inside: the sanctuary at the far end, the pews before it, the aisle clear between them.
        int altar = apse ? length - 3 : back - 1;
        int sanctuary = apse ? back - 1 : back - 2;
        draft.settle();
        draft.lanterns(west + 1, front + 1, sanctuary - 2);
        draft.lanterns(east - 1, front + 1, sanctuary - 2);
        draft.sanctuary(west + 1, east - 1, sanctuary, altar, span >= 9 ? 1 : 0, c);
        draft.pews(west + 1, east - 1, c, front + 3, sanctuary - 2);
        return draft;
    }

    /** A bell-cote on the front gable's peak: two piers, the bell between them, a little gable and a cross over it. */
    private static void belfryCote(Draft draft, Volume nave, int c, int z) {
        int peak = nave.top(c, z);
        for (int x : new int[] {c - 1, c + 1}) {
            for (int y = nave.top(x, z) + 1; y <= peak + 3; y++) {
                draft.put(x, y, z, Role.MASONRY);
            }
        }
        draft.put(c, peak + 1, z, Role.BELL);
        draft.put(c, peak + 3, z, Role.DRESSED);
        draft.put(c - 1, peak + 4, z, Role.MASONRY_STAIR, Facing.EAST);
        draft.put(c + 1, peak + 4, z, Role.MASONRY_STAIR, Facing.WEST);
        draft.put(c, peak + 4, z, Role.DRESSED);
        draft.put(c, peak + 5, z, Role.PARAPET);
        draft.put(c, peak + 6, z, Role.PARAPET);
    }

    /**
     * The parish church: a nave between two aisles under lean-to roofs, its clerestory over them, a
     * bell tower before the nave with the door in its foot, an apse beyond the nave.
     */
    private static Draft parish(int span, int length, SimRandom mass, SimRandom trim) {
        var draft = new Draft(span, length);
        int c = span / 2;
        int aisle = parishAisle(span);
        int west = 2 + aisle;
        int east = span - 1 - west;
        int side = parishTower(span);
        int h = side / 2;
        int aisleWall = 5 + mass.nextInt(2);
        int aisleTop = aisleWall + west - 1;
        int naveWall = aisleTop + 4 + mass.nextInt(2);
        int front = side;
        int back = length - 5;
        var nave = new Volume(west, east, front, back, naveWall, NAVE, WEST | EAST, false, Role.ROOF, Role.RIDGE);
        int ridge = nave.top(c, front + 1);
        int towerWall = ridge + 6 + mass.nextInt(3);
        var tower = draft.add(new Volume(c - h, c + h, 1, side, towerWall, SPIRE, ALL, true, Role.ROOF, Role.RIDGE));
        draft.add(nave);
        draft.add(new Volume(1, west, front, back, aisleWall, LEAN, WEST, false, Role.ROOF, Role.RIDGE));
        draft.add(new Volume(east, span - 2, front, back, aisleWall, LEAN, EAST, false, Role.ROOF, Role.RIDGE));
        int apseWall = naveWall - 3;
        draft.add(new Volume(west + 1, east - 1, back - 1, length - 2, apseWall, NAVE, WEST | EAST | SOUTH, false,
                Role.ROOF, Role.RIDGE));
        var bays = bays(front, back);
        for (int z : bays) {
            draft.buttress(0, z, aisleWall - 1, Facing.EAST);
            draft.buttress(span - 1, z, aisleWall - 1, Facing.WEST);
        }
        towerButtresses(draft, tower);
        draft.raise();
        draft.dress();
        var windows = windows(bays);
        for (int z : windows) {
            draft.lancet(1, z, 2, aisleWall - 1, Facing.WEST);
            draft.lancet(span - 2, z, 2, aisleWall - 1, Facing.EAST);
            draft.lancet(west, z, aisleTop + 2, naveWall - 1, Facing.WEST);
            draft.lancet(east, z, aisleTop + 2, naveWall - 1, Facing.EAST);
        }
        arcades(draft, west, east, front, back, aisleWall - 1, bays);
        // The apse: a tall window at its end and either side.
        draft.lancet(c, length - 2, 2, apseWall - 1, Facing.SOUTH);
        draft.lancet(west + 1, back + 1, 2, apseWall - 1, Facing.WEST);
        draft.lancet(east - 1, back + 1, 2, apseWall - 1, Facing.EAST);
        // The tower: its door, a window up its shaft, its belfry with the bell.
        towerDressing(draft, tower, 5, true);
        for (int x = c - (side == 7 ? 1 : 0); x <= c + (side == 7 ? 1 : 0); x++) {
            for (int y = 1; y <= 3; y++) {
                draft.put(x, y, side, Role.CLEAR);
                draft.interior[draft.grid.index(x, y, side)] = true;
            }
        }
        // One door in a narrow tower's foot, three in a broad one's.
        portal(draft, c, 1, h - 2);
        draft.settle();
        int sanctuary = back - 1;
        draft.lanterns(west + 1, front + 1, sanctuary - 2);
        draft.lanterns(east - 1, front + 1, sanctuary - 2);
        draft.lanterns(2, front + 2, back - 1);
        draft.lanterns(span - 3, front + 2, back - 1);
        draft.lantern(c - 1, 2);
        draft.sanctuary(west + 1, east - 1, sanctuary, length - 3, 1, c);
        draft.pews(west + 1, east - 1, c, front + 3, sanctuary - 2);
        return draft;
    }

    /** Opens the wall between nave and aisles in arches, the piers left standing at the bays' rows. */
    private static void arcades(Draft draft, int west, int east, int front, int back, int high, List<Integer> bays) {
        for (int z = front + 1; z < back; z++) {
            if (bays.contains(z)) {
                continue;
            }
            for (int x : new int[] {west, east}) {
                for (int y = 1; y <= high; y++) {
                    if (draft.stone(x, y, z)) {
                        draft.put(x, y, z, Role.CLEAR);
                        draft.interior[draft.grid.index(x, y, z)] = true;
                    }
                }
            }
        }
    }

    /** Stepped buttresses at a tower's front corners, set square to both its faces. */
    private static void towerButtresses(Draft draft, Volume tower) {
        int height = 6;
        for (int x : new int[] {tower.x0(), tower.x1()}) {
            draft.buttress(x, tower.z0() - 1, height, Facing.SOUTH);
        }
        draft.buttress(tower.x0() - 1, tower.z0(), height, Facing.EAST);
        draft.buttress(tower.x1() + 1, tower.z0(), height, Facing.WEST);
    }

    /**
     * A tower's insides and dress: the vault over its ground floor at {@code vault}, its shaft
     * dressed in courses, windows up it, its belfry with an opening each side and the bell on its
     * floor, a finial on the spire and pinnacles at the spire's eaves.
     */
    private static void towerDressing(Draft draft, Volume tower, int vault, boolean windows) {
        int belfry = tower.wall() - 4;
        int cx = tower.centreX();
        int cz = tower.centreZ();
        for (int z = tower.z0() + 1; z < tower.z1(); z++) {
            for (int x = tower.x0() + 1; x < tower.x1(); x++) {
                draft.put(x, vault, z, Role.MASONRY);
                draft.put(x, belfry - 1, z, Role.MASONRY);
            }
        }
        for (int z = tower.z0(); z <= tower.z1(); z++) {
            for (int x = tower.x0(); x <= tower.x1(); x++) {
                if (tower.rim(x, z)) {
                    for (int y : new int[] {vault, belfry - 1}) {
                        if (draft.is(x, y, z, Role.MASONRY)) {
                            draft.put(x, y, z, Role.DRESSED);
                        }
                    }
                }
            }
        }
        int wide = tower.x1() - tower.x0() >= 6 ? 1 : 0;
        for (var face : Facing.values()) {
            int along = face.dx() == 0 ? cx : cz;
            for (int u = along - wide; u <= along + wide; u += Math.max(1, 2 * wide)) {
                int x = face.dx() == 0 ? u : face == Facing.EAST ? tower.x1() : tower.x0();
                int z = face.dz() == 0 ? u : face == Facing.SOUTH ? tower.z1() : tower.z0();
                for (int y = belfry; y < belfry + 3; y++) {
                    if (draft.stone(x, y, z)) {
                        draft.put(x, y, z, Role.CLEAR);
                    }
                }
                draft.add(x + face.dx(), belfry + 3, z + face.dz(), Role.CORBEL, face.rotated(2));
                if (windows && face != Facing.SOUTH && belfry - 4 > vault + 2) {
                    draft.lancet(x, z, belfry - 5, belfry - 4, face);
                }
            }
        }
        draft.put(cx, belfry, cz, Role.BELL);
        int apex = tower.top(cx, cz);
        draft.add(cx, apex + 1, cz, Role.PARAPET);
        draft.add(cx, apex + 2, cz, Role.PARAPET);
        for (int x : new int[] {tower.x0() - 1, tower.x1() + 1}) {
            for (int z : new int[] {tower.z0() - 1, tower.z1() + 1}) {
                if (!draft.empty(x, tower.wall(), z)) {
                    draft.add(x, tower.wall() + 1, z, Role.PARAPET);
                }
            }
        }
    }

    /**
     * The doorway in the wall at row {@code z}: {@code half} doors either side of the middle one, a
     * frame of dressed stone, and a pointed hood of stone stairs standing out before it on piers,
     * pinnacles at its feet.
     */
    private static void portal(Draft draft, int c, int z, int half) {
        int high = 3 + half;
        for (int y = 1; y <= high; y++) {
            for (int x = c - half - 1; x <= c + half + 1; x++) {
                if (draft.stone(x, y, z)) {
                    draft.put(x, y, z, Role.DRESSED);
                }
            }
        }
        for (int x = c - half; x <= c + half; x++) {
            draft.door(x, z, Facing.NORTH);
        }
        draft.doorX = c;
        draft.doorZ = z;
        int out = z - 1;
        int pier = half + 1;
        for (int x : new int[] {c - pier, c + pier}) {
            for (int y = 1; y <= high; y++) {
                draft.add(x, y, out, Role.DRESSED);
            }
        }
        draft.canopy(new Volume(c - pier, c + pier, out, out, high, LEAN, WEST | EAST, false, Role.MASONRY_STAIR,
                Role.DRESSED));
        for (int x : new int[] {c - pier - 1, c + pier + 1}) {
            if (draft.is(x, high, out, Role.MASONRY_STAIR)) {
                draft.add(x, high + 1, out, Role.PARAPET);
            }
        }
        for (int x = c - half; x <= c + half; x++) {
            draft.put(x, 0, out, Role.PAVING);
        }
    }

    /**
     * The cathedral: a nave and aisles crossed by transepts reaching out past the aisles, twin
     * towers at the west front over the portal, a rose window, flying buttresses over the aisles, a
     * choir and an apse.
     */
    private static Draft cathedral(int span, int length, SimRandom mass, SimRandom trim) {
        var draft = new Draft(span, length);
        int c = span / 2;
        int arm = 2;
        int aisle = 3;
        int aisleWest = 1 + arm;
        int west = aisleWest + aisle + 1;
        int east = span - 1 - west;
        int aisleEast = span - 1 - aisleWest;
        int aisleWall = 5 + mass.nextInt(2);
        int aisleTop = aisleWall + (west - aisleWest);
        int naveWall = aisleTop + 5 + mass.nextInt(2);
        int back = length - 5;
        int towerBack = 5;
        int crossing = east - west;
        int room = back - towerBack - crossing;
        int t0 = towerBack + Math.max(8, room * 2 / 3);
        if (back - (t0 + crossing) < 4) {
            t0 = back - 4 - crossing;
        }
        int t1 = t0 + crossing;
        var nave = new Volume(west, east, 1, back, naveWall, NAVE, WEST | EAST, false, Role.ROOF, Role.RIDGE);
        int ridge = nave.top(c, 2);
        int towerWall = ridge + 9 + mass.nextInt(3);
        // Before a wide nave the towers take a column of it each, to stand as stout as it is tall.
        int towerSide = west - aisleWest + 1 + (east - west - 1 >= 9 ? 2 : 0);
        var towers = List.of(
                draft.add(new Volume(aisleWest, aisleWest + towerSide - 1, 1, towerBack, towerWall, NEEDLE, ALL, true,
                        Role.MASONRY_STAIR, Role.DRESSED, Role.MASONRY)),
                draft.add(new Volume(aisleEast - towerSide + 1, aisleEast, 1, towerBack, towerWall, NEEDLE, ALL, true,
                        Role.MASONRY_STAIR, Role.DRESSED, Role.MASONRY)));
        draft.add(nave);
        draft.add(new Volume(1, span - 2, t0, t1, naveWall, NAVE, NORTH | SOUTH, false, Role.ROOF, Role.RIDGE));
        draft.add(new Volume(aisleWest, west, 1, back, aisleWall, LEAN, WEST, false, Role.ROOF, Role.RIDGE));
        draft.add(new Volume(east, aisleEast, 1, back, aisleWall, LEAN, EAST, false, Role.ROOF, Role.RIDGE));
        int apseWall = naveWall - 4;
        draft.add(new Volume(west + 1, east - 1, back - 1, length - 2, apseWall, NAVE, WEST | EAST | SOUTH, false,
                Role.ROOF, Role.RIDGE));
        var westBays = bays(towerBack, t0);
        var choirBays = bays(t1, back);
        var piers = new ArrayList<Integer>();
        piers.addAll(westBays.subList(1, westBays.size() - 1));
        piers.addAll(choirBays.subList(1, choirBays.size() - 1));
        for (int z : piers) {
            // The flying buttresses' piers, low beside the aisles' walls, tall beyond.
            for (int x : new int[] {aisleWest - 1, aisleEast + 1}) {
                for (int y = 1; y < aisleWall; y++) {
                    draft.add(x, y, z, Role.MASONRY);
                }
            }
            for (int x : new int[] {aisleWest - 2, aisleEast + 2}) {
                for (int y = 1; y <= aisleWall + 3; y++) {
                    draft.add(x, y, z, Role.MASONRY);
                }
            }
        }
        for (int z : new int[] {t0, t1}) {
            draft.buttress(0, z, naveWall - 3, Facing.EAST);
            draft.buttress(span - 1, z, naveWall - 3, Facing.WEST);
        }
        draft.buttress(1, t0 - 1, naveWall - 3, Facing.SOUTH);
        draft.buttress(span - 2, t0 - 1, naveWall - 3, Facing.SOUTH);
        draft.buttress(1, t1 + 1, naveWall - 3, Facing.NORTH);
        draft.buttress(span - 2, t1 + 1, naveWall - 3, Facing.NORTH);
        for (var tower : towers) {
            towerButtresses(draft, tower);
        }
        draft.raise();
        draft.dress();
        for (int z : piers) {
            flyer(draft, aisleWest - 2, west, aisleWall, Facing.EAST, z);
            flyer(draft, aisleEast + 2, east, aisleWall, Facing.WEST, z);
        }
        var windows = new ArrayList<Integer>();
        windows.addAll(windows(westBays));
        windows.addAll(windows(choirBays));
        for (int z : windows) {
            draft.lancet(aisleWest, z, 2, aisleWall - 1, Facing.WEST);
            draft.lancet(aisleEast, z, 2, aisleWall - 1, Facing.EAST);
            draft.lancet(west, z, aisleTop + 2, naveWall - 1, Facing.WEST);
            draft.lancet(east, z, aisleTop + 2, naveWall - 1, Facing.EAST);
        }
        arcades(draft, west, east, towerBack, t0, aisleWall - 1, westBays);
        arcades(draft, west, east, t1, back, aisleWall - 1, choirBays);
        // The transepts: a rose in each end over two tall windows, tall windows in their sides.
        int tc = (t0 + t1) / 2;
        int roseRadius = crossing >= 8 ? 2 : 1;
        for (var end : List.of(new int[] {1, Facing.WEST.ordinal()}, new int[] {span - 2, Facing.EAST.ordinal()})) {
            var out = Facing.values()[end[1]];
            draft.rose(end[0], naveWall + 1, tc, roseRadius, out, t0 + 1, t1 - 1);
            draft.lancet(end[0], tc - 2, 2, naveWall - 4, out);
            draft.lancet(end[0], tc + 2, 2, naveWall - 4, out);
            draft.lancet(end[0], tc, 3, naveWall - 5, out);
        }
        for (int x : new int[] {2, span - 3}) {
            draft.lancet(x, t0, 2, naveWall - 2, Facing.NORTH);
            draft.lancet(x, t1, 2, naveWall - 2, Facing.SOUTH);
        }
        for (int x : new int[] {(aisleWest + west) / 2, (aisleEast + east + 1) / 2}) {
            draft.lancet(x, t0, aisleTop + 1, naveWall - 1, Facing.NORTH);
            draft.lancet(x, t1, aisleTop + 1, naveWall - 1, Facing.SOUTH);
        }
        // The apse: tall windows all round.
        draft.lancet(c, length - 2, 2, apseWall - 1, Facing.SOUTH);
        draft.lancet(west + 1, back + 1, 2, apseWall - 1, Facing.WEST);
        draft.lancet(east - 1, back + 1, 2, apseWall - 1, Facing.EAST);
        // The towers: open to the aisle and the nave below, a belfry above.
        for (var tower : towers) {
            towerDressing(draft, tower, aisleWall, true);
            int inward = tower.x0() < c ? tower.x1() : tower.x0();
            for (int y = 1; y <= 3; y++) {
                for (var cell : List.of(new int[] {tower.centreX(), tower.z1()}, new int[] {inward, tower.centreZ()})) {
                    draft.put(cell[0], y, cell[1], Role.CLEAR);
                    draft.interior[draft.grid.index(cell[0], y, cell[1])] = true;
                }
            }
        }
        // The west front: the great portal, three lancets over it and the rose under the gable.
        portal(draft, c, 1, 1);
        int roseY = naveWall + 1;
        draft.rose(c, roseY, 1, east - west >= 10 ? 2 : 1, Facing.NORTH, towers.get(0).x1() + 1, towers.get(1).x0() - 1);
        for (int x = c - 2; x <= c + 2; x += 2) {
            draft.lancet(x, 1, 8, roseY - 4, Facing.NORTH);
        }
        if (trim.nextInt(2) == 0) {
            fleche(draft, c, tc, nave.top(c, tc));
        }
        draft.settle();
        int sanctuary = back - 1;
        draft.lanterns(west + 1, 2, t0 - 1);
        draft.lanterns(east - 1, 2, t0 - 1);
        draft.lanterns(aisleWest + 1, towerBack + 1, back - 1);
        draft.lanterns(aisleEast - 1, towerBack + 1, back - 1);
        draft.lanterns(2, tc, tc);
        draft.lanterns(span - 3, tc, tc);
        for (var tower : towers) {
            draft.lantern(tower.centreX(), tower.centreZ());
        }
        draft.lanterns(west + 1, t1 + 1, sanctuary - 1);
        draft.lanterns(east - 1, t1 + 1, sanctuary - 1);
        draft.sanctuary(west + 1, east - 1, sanctuary, length - 3, 1, c);
        draft.pews(west + 1, east - 1, c, towerBack + 1, t0 - 2);
        return draft;
    }

    /**
     * A flying buttress at row {@code z}: from its pier at {@code pier} it leaps over the aisle's
     * roof to the nave's wall at {@code wall}, a sloping beam of stone stairs over stone stairs
     * upturned, with a pinnacle on the pier.
     */
    private static void flyer(Draft draft, int pier, int wall, int aisleWall, Facing toWall, int z) {
        int top = aisleWall + 3;
        draft.add(pier, top + 1, z, Role.PARAPET);
        draft.add(pier, top + 2, z, Role.PARAPET);
        int y = top - 1;
        for (int x = pier + toWall.dx(); x != wall; x += toWall.dx()) {
            draft.add(x, y, z, Role.CORBEL, toWall.rotated(2));
            draft.add(x, y + 1, z, Role.MASONRY_STAIR, toWall);
            y++;
        }
    }

    /** A flèche over the crossing: a little spire of the roof's stairs about a stone needle. */
    private static void fleche(Draft draft, int x, int z, int ridge) {
        draft.add(x, ridge + 1, z, Role.DRESSED);
        for (var side : Facing.values()) {
            draft.add(x + side.dx(), ridge + 1, z + side.dz(), Role.ROOF, side.rotated(2));
        }
        for (int y = ridge + 2; y <= ridge + 5; y++) {
            draft.add(x, y, z, Role.PARAPET);
        }
    }
}
