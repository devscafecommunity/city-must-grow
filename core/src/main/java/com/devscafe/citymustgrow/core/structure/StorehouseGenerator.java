package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.core.building.Facing;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * A storehouse: a long hall of stone on a battered footing, its corners dressed, buttresses along
 * its long walls and a pair of cart doors under a dressed lintel in one gable end; over it a big
 * roof that overhangs on every side, its gables jettied out on corbels and framed in timber, a
 * loft hatch and a hoist beam over the cart doors. Along one long side it may keep a loading
 * porch, the roof running on over it as a lower lean-to on posts, with a side door onto it. With a
 * second floor the upper storey is timber-framed and jettied out over the stone, reached by a
 * flight of stairs inside. Within, hay and barrels are stacked along the long walls, the aisle
 * between them and the way in from the doors kept clear, and lanterns stand on barrels wherever
 * the hall would otherwise be dark. It holds no beds.
 *
 * <p>The roof is always of two slopes, even in a palette that builds flat: a store's roof must shed
 * the rain from its goods, and the desert's rare storms do not spare them.
 *
 * <p>Its steps each draw from their own random stream, as a house's do: the walls' height, the
 * porch and the hall's turn ({@link Phase#MASSING}), the cart doors' place ({@link Phase#FACADE}),
 * the stacks and the lanterns ({@link Phase#INTERIOR}) and the goods on the porch
 * ({@link Phase#TRIM}); then the cells are checked ({@link VoxelValidator}, {@link Phase#VOXEL}).
 *
 * <p>It is drawn with its ridge running north to south, its cart doors in the south gable and its
 * porch on the east side; then mirrored as the seed says and flipped on its diagonal if the ridge
 * is to run east to west, so there is one drawing to get right.
 */
public final class StorehouseGenerator implements StructureGenerator {

    public static final String TYPE = "storehouse";
    public static final int VERSION = 2;
    /** The shortest side, overhangs included: a hall of five inside, under a roof that overhangs it. */
    public static final int MIN_SIZE = 9;
    /** The longest side, overhangs included. */
    public static final int MAX_SIZE = 21;
    /** The widest span under one roof: a wider one would rise higher than the hall is long. */
    public static final int MAX_SPAN = 15;
    /** A store is a long hall: its longer side is at least this. */
    public static final int MIN_LENGTH = 11;
    /** From this length on a storehouse may have a second floor: the stairs up need the room. */
    public static final int STOREYED_FROM = 13;
    /** Nor is a second floor had under this span: the flight takes a lane of the hall beside the cart doors. */
    public static final int STOREYED_SPAN = 10;
    public static final int MAX_FLOORS = 2;

    /** How many columns the loading porch takes: a walk under the eaves, the posts, the lean-to's edge. */
    static final int PORCH = 3;
    /** The hall keeps at least this many cells across inside when a porch takes its side. */
    static final int PORCH_ROOM = 5;
    /** The walls of the upper storey, its sill beam not counted, its plate counted. */
    static final int UPPER = 3;
    /** The knee wall of a wide hall of one floor, counted alike: a course of infill and the plate. */
    static final int KNEE = 2;
    /** From this span on a hall of one floor stands a knee wall of timber on its stone. */
    static final int KNEE_FROM = 11;
    /** From this span of roof and this length on, a louvred vent stands on the middle of the ridge. */
    static final int VENT_SPAN = 11;
    static final int VENT_LENGTH = 15;
    /** The level of the small windows in the stone, over the hay stacked against the walls. */
    static final int SILL = 3;
    /** How far a lantern's light carries before the floor is too dim to keep the night's creatures off. */
    static final int LIT = 12;
    /** The beat of the long walls: a buttress, then a window, every this many cells. */
    private static final int BAY = 4;
    /** Rows inside the cart doors kept clear of stores, for a cart to come in and turn. */
    private static final int CART_ROOM = 2;
    /** One cell in this many along the porch's posts holds goods waiting to be loaded. */
    private static final int GOODS_IN = 3;

    /**
     * The hall as drawn: {@code span} across (x), {@code length} along the ridge (z), walls of
     * stone {@code ground} high, a second floor if {@code storeyed}, a knee wall of timber over
     * the stone if {@code knee} (a wide hall of one floor, whose roof would crush its walls), a
     * porch on the east if {@code porch}. The gables are jettied out by one over the stone at both
     * ends; a frame (a second floor or a knee wall) is jettied out over the long walls too, but
     * for the side the porch leans on.
     */
    private record Massing(int span, int length, int ground, boolean storeyed, boolean knee, boolean porch) {

        /** Whether walls of timber stand on the stone: a second floor's or a knee wall. */
        boolean framed() {
            return storeyed || knee;
        }

        int jetty() {
            return framed() ? 1 : 0;
        }

        /** The stone hall's walls: west and east, north and south. */
        int gx0() {
            return 1 + jetty();
        }

        int gx1() {
            return porch ? span - 1 - PORCH : span - 2 - jetty();
        }

        int gz0() {
            return 2;
        }

        int gz1() {
            return length - 3;
        }

        /** The frame over the stone: its walls (a second floor's) or only its gables. */
        int ux0() {
            return gx0() - jetty();
        }

        int ux1() {
            return porch ? gx1() : gx1() + jetty();
        }

        int uz0() {
            return gz0() - 1;
        }

        int uz1() {
            return gz1() + 1;
        }

        /** The roof's edges across: one beyond the frame on each side. */
        int rx0() {
            return ux0() - 1;
        }

        int rx1() {
            return ux1() + 1;
        }

        int innerWidth() {
            return gx1() - gx0() - 1;
        }

        /** The level of the frame's sill beam, and of the upper floor's boards. */
        int deck() {
            return ground + 1;
        }

        /** The level of the top of the walls the roof rests on. */
        int top() {
            return storeyed ? deck() + UPPER : knee ? deck() + KNEE : ground;
        }

        /** The level of the windows in the frame. */
        int frameSill() {
            return storeyed ? deck() + 2 : deck() + 1;
        }

        boolean isRidge(int x) {
            int roofSpan = rx1() - rx0() + 1;
            return roofSpan % 2 == 1 && x - rx0() == roofSpan / 2;
        }

        /** The level of the roof over column {@code x}: at the top of the walls at its edge, a step up each cell in. */
        int roofY(int x) {
            int in = Math.min(x - rx0(), rx1() - x);
            return top() + in - (isRidge(x) ? 1 : 0);
        }

        /** The level of the top of the roof: its ridge, or the two steps meeting where it has none. */
        int ridgeY() {
            return roofY(rx0() + (rx1() - rx0()) / 2);
        }

        /** Whether a louvred vent stands on the ridge: on a big roof, which would otherwise be one bare plane. */
        boolean vented() {
            return rx1() - rx0() + 1 >= VENT_SPAN && length >= VENT_LENGTH;
        }

        /** The vent's cap is a little gable roof: a ridge over an odd roof, two steps meeting a step higher over an even one. */
        int height() {
            int vent = !vented() ? 0 : (rx1() - rx0()) % 2 == 0 ? 2 : 3;
            return ridgeY() + 1 + vent;
        }

        boolean inHall(int x, int z) {
            return x >= gx0() && x <= gx1() && z >= gz0() && z <= gz1();
        }

        boolean isHallWall(int x, int z) {
            return inHall(x, z) && (x == gx0() || x == gx1() || z == gz0() || z == gz1());
        }

        boolean isHallCorner(int x, int z) {
            return (x == gx0() || x == gx1()) && (z == gz0() || z == gz1());
        }

        boolean inFrame(int x, int z) {
            return x >= ux0() && x <= ux1() && z >= uz0() && z <= uz1();
        }

        boolean isFrameWall(int x, int z) {
            return inFrame(x, z) && (x == ux0() || x == ux1() || z == uz0() || z == uz1());
        }

        boolean inUpperRoom(int x, int z) {
            return framed() && inFrame(x, z) && !isFrameWall(x, z);
        }

        /** Where a cell lies in the beat of the long walls, counted so that the beat sits evenly between the gables. */
        int bay(int z) {
            int offset = ((gz1() - gz0()) % BAY) / 2;
            return Math.floorMod(z - gz0() - offset, BAY);
        }

        boolean buttressAt(int z) {
            return bay(z) == 0 && z > gz0() + 1 && z < gz1() - 1;
        }

        boolean windowAt(int z) {
            return bay(z) == BAY / 2 && z > gz0() && z < gz1();
        }
    }

    private record Cell(int x, int z) {

        int distanceTo(Cell other) {
            return Math.abs(x - other.x) + Math.abs(z - other.z);
        }
    }

    /** The cart doors' two leaves, side by side in the south gable; {@code side} the porch's side door, if any. */
    private record Doors(int west, int east, int side) {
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
            return new Outcome.Inviable(Phase.PROGRAM, "not a storehouse of version " + VERSION);
        }
        if (Palettes.find(recipe.palette()).isEmpty()) {
            return new Outcome.Inviable(Phase.PROGRAM, "no palette " + recipe.palette());
        }
        if (recipe.floors() > MAX_FLOORS || recipe.beds() != 0) {
            return new Outcome.Inviable(Phase.PROGRAM, "a storehouse has up to " + MAX_FLOORS + " floors and no beds");
        }
        int shorter = Math.min(recipe.width(), recipe.depth());
        int longer = Math.max(recipe.width(), recipe.depth());
        if (shorter < MIN_SIZE || shorter > MAX_SPAN || longer < MIN_LENGTH || longer > MAX_SIZE) {
            return new Outcome.Inviable(Phase.MASSING, "a storehouse spans " + MIN_SIZE + " to " + MAX_SPAN + " and is "
                    + MIN_LENGTH + " to " + MAX_SIZE + " long");
        }
        boolean storeyed = recipe.floors() == 2;
        if (storeyed && (longer < STOREYED_FROM || shorter < STOREYED_SPAN)) {
            return new Outcome.Inviable(Phase.STAIRS, "a storehouse of two floors is at least " + STOREYED_SPAN + " by "
                    + STOREYED_FROM);
        }
        var mass = Phase.MASSING.random(recipe.seed());
        // Every number is drawn whatever comes of it, so the draws that follow are the seed's alike for every size.
        boolean turned = mass.nextInt(2) == 1;
        int rise = mass.nextInt(2);
        boolean wantsPorch = mass.nextInt(3) != 0;
        boolean mirrorX = mass.nextInt(2) == 1;
        boolean mirrorZ = mass.nextInt(2) == 1;
        // The ridge runs along the longer side; a square store takes either.
        boolean flipped = recipe.width() > recipe.depth() || (recipe.width() == recipe.depth() && turned);
        int span = flipped ? recipe.depth() : recipe.width();
        int length = flipped ? recipe.width() : recipe.depth();
        boolean knee = !storeyed && span >= KNEE_FROM;
        // Stone of four or five under a frame, of five or six where the roof rests on the stone itself.
        int ground = (storeyed || knee ? 4 : 5) + rise;
        // The porch's lean-to steps down twice from the eaves: the walls need five to keep two of headroom at its edge.
        var withPorch = new Massing(span, length, Math.max(ground, 5), storeyed, knee, true);
        var massing = wantsPorch && withPorch.innerWidth() >= PORCH_ROOM ? withPorch
                : new Massing(span, length, ground, storeyed, knee, false);

        var facade = Phase.FACADE.random(recipe.seed());
        int inner = massing.innerWidth();
        // Two leaves in the middle of the gable; where the middle is one cell, the pair takes a side of it.
        int west = massing.gx0() + 1 + (inner - 2) / 2 + (inner % 2 == 1 ? facade.nextInt(2) : 0);
        int side = massing.porch() ? sideDoor(massing) : -1;
        var doors = new Doors(west, west + 1, side);

        var anchors = new ArrayList<Anchor>();
        var grid = voxelise(massing, doors, recipe, anchors);
        anchors.addFirst(new Anchor(Anchor.Kind.ENTRANCE, doors.west(), 1, massing.gz1(), Facing.SOUTH));

        var drawn = new StructurePlan(recipe, grid, Facing.SOUTH, anchors);
        var mirrored = mirrored(drawn, mirrorX, mirrorZ);
        var plan = flipped
                ? new StructurePlan(recipe, mirrored.grid().transposed(), Grid.transposed(mirrored.front()),
                        mirrored.anchors().stream().map(Anchor::transposed).toList())
                : mirrored;
        var flaws = VoxelValidator.check(plan, List.of(AgentProfile.VILLAGER, AgentProfile.PLAYER));
        if (!flaws.isEmpty()) {
            return new Outcome.Inviable(Phase.VOXEL, flaws.getFirst().toString());
        }
        // Sound as it stands; then what furnishes its rooms, which leaves it so.
        return new Outcome.Built(Furnishing.furnish(plan, Furnishing.Use.STOREHOUSE, Phase.FURNISHING.random(recipe.seed())));
    }

    /** The side door onto the porch: in the window's place nearest the middle of the long wall. */
    private static int sideDoor(Massing massing) {
        int middle = (massing.gz0() + massing.gz1()) / 2;
        int best = middle;
        for (int z = massing.gz0() + 1; z < massing.gz1(); z++) {
            if (massing.windowAt(z) && (!massing.windowAt(best) || Math.abs(z - middle) < Math.abs(best - middle))) {
                best = z;
            }
        }
        return best;
    }

    private static Grid voxelise(Massing massing, Doors doors, StructureRecipe recipe, List<Anchor> anchors) {
        var grid = new Grid(massing.span(), massing.height(), massing.length());
        land(grid, massing, doors);
        hall(grid, massing);
        if (massing.framed()) {
            frame(grid, massing);
        }
        gables(grid, massing);
        roof(grid, massing);
        vent(grid, massing);
        porch(grid, massing);
        corbels(grid, massing);
        footing(grid, massing, doors);
        openings(grid, massing, doors);
        var steps = massing.storeyed() ? stairs(grid, massing) : List.<Cell>of();
        var interior = Phase.INTERIOR.random(recipe.seed());
        stock(grid, massing, 1, groundRoom(massing), groundKept(massing, doors, steps), 3, interior,
                anchors);
        if (massing.storeyed()) {
            stock(grid, massing, massing.deck() + 1, upperRoom(massing), upperKept(massing, doors, steps), 2, interior,
                    anchors);
        }
        goods(grid, massing, doors, Phase.TRIM.random(recipe.seed()), anchors);
        return grid;
    }

    /**
     * The bottom layer and the air: the stone's footing and the floor take the land's place in the
     * hall, boards under the porch, paving before the cart doors; every cell under the roof (or the
     * porch's lean-to) is cleared.
     */
    private static void land(Grid grid, Massing massing, Doors doors) {
        for (int z = 0; z < massing.length(); z++) {
            for (int x = 0; x < massing.span(); x++) {
                Role floor;
                if (massing.isHallWall(x, z)) {
                    floor = Role.PLINTH;
                } else if (massing.inHall(x, z)) {
                    floor = Role.FLOOR;
                } else if (massing.porch() && x > massing.gx1() && x <= massing.gx1() + 2 && z >= massing.gz0()
                        && z <= massing.gz1()) {
                    floor = Role.DECK;
                } else if (z > massing.gz1() && x >= doors.west() - 1 && x <= doors.east() + 1) {
                    floor = Role.PAVING;
                } else {
                    floor = Role.GROUND;
                }
                grid.set(x, 0, z, floor);
                int over = x <= massing.rx1() ? massing.roofY(x) : massing.ground() - (x - massing.rx1());
                for (int y = 1; y < over; y++) {
                    grid.set(x, y, z, Role.CLEAR);
                }
            }
        }
    }

    /**
     * The stone hall: masonry, dressed stone at the corners; under a one-floor roof the long walls end
     * in a plate of the frame's wood the rafters rest on.
     */
    private static void hall(Grid grid, Massing massing) {
        for (int z = massing.gz0(); z <= massing.gz1(); z++) {
            for (int x = massing.gx0(); x <= massing.gx1(); x++) {
                if (!massing.isHallWall(x, z)) {
                    continue;
                }
                boolean longWall = x == massing.gx0() || x == massing.gx1();
                for (int y = 1; y <= massing.ground(); y++) {
                    Role role = massing.isHallCorner(x, z) ? Role.DRESSED
                            : longWall && y == massing.ground() && !massing.framed() ? Role.BEAM
                            : Role.MASONRY;
                    grid.set(x, y, z, role);
                }
            }
        }
    }

    /**
     * The frame on the stone, an upper storey or a knee wall: posts and beams filled with the
     * palette's wall, standing on a sill beam (at the level of the upper floor's boards, where there
     * is one) and closed by a plate under the roof; a post at each corner and at every buttress's
     * beat along the long walls, at each side of the middle of the gables.
     */
    private static void frame(Grid grid, Massing massing) {
        int deck = massing.deck();
        for (int z = massing.uz0(); z <= massing.uz1(); z++) {
            for (int x = massing.ux0(); x <= massing.ux1(); x++) {
                if (massing.inUpperRoom(x, z)) {
                    if (massing.storeyed()) {
                        grid.set(x, deck, z, Role.FLOOR);
                    }
                    continue;
                }
                boolean gable = z == massing.uz0() || z == massing.uz1();
                boolean corner = (x == massing.ux0() || x == massing.ux1()) && gable;
                boolean post = corner || (!gable && massing.bay(z) == 0) || (gable && framesMiddle(massing, x));
                for (int y = deck; y <= massing.top(); y++) {
                    Role role = y == deck || y == massing.top() ? Role.BEAM : post ? Role.POST : Role.WALL;
                    grid.set(x, y, z, role);
                }
            }
        }
    }

    /** Whether the column is one of the two framing the middle of a gable (where the hatch and the doors are). */
    private static boolean framesMiddle(Massing massing, int x) {
        int inner = massing.innerWidth();
        int west = massing.gx0() + 1 + (inner - 2) / 2;
        // The pair of the frame is fixed by the hall alone, whatever side the doors took of an odd middle.
        return (x == west - 1 || x == west + 2 + (inner % 2)) && x > massing.ux0() && x < massing.ux1();
    }

    /**
     * The gables, jettied out by one over the stone: planks in a frame, a sill beam along their foot
     * where they stand on the corbels, posts each side of the middle.
     */
    private static void gables(Grid grid, Massing massing) {
        int base = massing.top() + 1;
        for (int z : new int[] {massing.uz0(), massing.uz1()}) {
            for (int x = massing.ux0(); x <= massing.ux1(); x++) {
                for (int y = base; y < massing.roofY(x); y++) {
                    Role role = !massing.framed() && y == base ? Role.BEAM
                            : framesMiddle(massing, x) ? Role.POST
                            : Role.GABLE;
                    grid.set(x, y, z, role);
                }
            }
        }
    }

    /** The roof: from one cell beyond the frame on each side to one beyond each gable, stepping up to the ridge. */
    private static void roof(Grid grid, Massing massing) {
        int middle = (massing.rx0() + massing.rx1() + 1) / 2;
        for (int z = 0; z < massing.length(); z++) {
            for (int x = massing.rx0(); x <= massing.rx1(); x++) {
                if (massing.isRidge(x)) {
                    grid.set(x, massing.roofY(x), z, Role.RIDGE);
                } else {
                    grid.set(x, massing.roofY(x), z, Role.ROOF, x < middle ? Facing.EAST : Facing.WEST);
                }
            }
        }
    }

    /**
     * The vent on the middle of the ridge: a louvre of rails between two posts, three cells long,
     * under a little roof of its own that overhangs it all round.
     */
    private static void vent(Grid grid, Massing massing) {
        if (!massing.vented()) {
            return;
        }
        int west = massing.rx0() + (massing.rx1() - massing.rx0()) / 2;
        int east = massing.rx0() + (massing.rx1() - massing.rx0() + 1) / 2;
        int y = massing.ridgeY() + 1;
        int middle = massing.length() / 2;
        for (int z = middle - 2; z <= middle + 2; z++) {
            boolean body = Math.abs(z - middle) <= 1;
            for (int x = west; x <= east; x++) {
                if (body) {
                    grid.set(x, y, z, Math.abs(z - middle) == 1 ? Role.POST : Role.RAIL);
                }
            }
            grid.set(west - 1, y + 1, z, Role.ROOF, Facing.EAST);
            grid.set(east + 1, y + 1, z, Role.ROOF, Facing.WEST);
            if (west == east) {
                grid.set(west, y + 1, z, Role.RIDGE);
            } else {
                if (body) {
                    grid.set(west, y + 1, z, Role.GABLE);
                    grid.set(east, y + 1, z, Role.GABLE);
                }
                grid.set(west, y + 2, z, Role.ROOF, Facing.EAST);
                grid.set(east, y + 2, z, Role.ROOF, Facing.WEST);
            }
        }
    }

    /**
     * The loading porch along the east wall: its lean-to carries on the roof's slope from the eaves
     * (from the top of the stone, under the eaves of a second floor), a step down over the posts
     * and one more beyond them, as long as the frame, a step short of the roof's verge at each end;
     * posts at the hall's corners and between.
     */
    private static void porch(Grid grid, Massing massing) {
        if (!massing.porch()) {
            return;
        }
        int wall = massing.gx1();
        for (int z = massing.uz0(); z <= massing.uz1(); z++) {
            for (int out = massing.framed() ? 1 : 2; out <= PORCH; out++) {
                grid.set(wall + out, massing.ground() + 1 - out, z, Role.AWNING, Facing.WEST);
            }
        }
        int posts = wall + 2;
        int along = massing.gz1() - massing.gz0();
        int bays = (along + BAY - 1) / BAY;
        for (int bay = 0; bay <= bays; bay++) {
            int z = massing.gz0() + Math.round((float) bay * along / bays);
            for (int y = 1; y < massing.ground() - 1; y++) {
                grid.set(posts, y, z, Role.POST);
            }
        }
    }

    /**
     * The corbels the jetties stand on, a stone step upside down at the top of the stone under every
     * cell of the frame that leans out over it: under the gables, and under a second floor's long walls.
     */
    private static void corbels(Grid grid, Massing massing) {
        int y = massing.ground();
        for (int x = massing.ux0(); x <= massing.ux1(); x++) {
            grid.set(x, y, massing.uz0(), Role.CORBEL, Facing.SOUTH);
            grid.set(x, y, massing.uz1(), Role.CORBEL, Facing.NORTH);
        }
        if (!massing.framed()) {
            return;
        }
        for (int z = massing.gz0(); z <= massing.gz1(); z++) {
            grid.set(massing.ux0(), y, z, Role.CORBEL, Facing.EAST);
            if (!massing.porch()) {
                grid.set(massing.ux1(), y, z, Role.CORBEL, Facing.WEST);
            }
        }
    }

    /**
     * The footing: a battered course of stone steps round the foot of the walls (not before the cart
     * doors, nor where the porch's boards are), and a buttress at every beat of the long walls,
     * reaching up under the eaves or the jetty.
     */
    private static void footing(Grid grid, Massing massing, Doors doors) {
        int west = massing.gx0() - 1;
        int east = massing.gx1() + 1;
        for (int z = massing.gz0(); z <= massing.gz1(); z++) {
            grid.set(west, 1, z, Role.MASONRY_STAIR, Facing.EAST);
            if (!massing.porch()) {
                grid.set(east, 1, z, Role.MASONRY_STAIR, Facing.WEST);
            }
        }
        for (int x = massing.gx0(); x <= massing.gx1(); x++) {
            grid.set(x, 1, massing.gz0() - 1, Role.MASONRY_STAIR, Facing.SOUTH);
            if (x < doors.west() - 2 || x > doors.east() + 2) {
                grid.set(x, 1, massing.gz1() + 1, Role.MASONRY_STAIR, Facing.NORTH);
            }
        }
        // The buttresses stop a step short of the eaves; under a jetty they rise into its corbels.
        int height = massing.framed() ? massing.ground() - 2 : massing.ground() - 3;
        for (int z = massing.gz0(); z <= massing.gz1(); z++) {
            if (!massing.buttressAt(z)) {
                continue;
            }
            for (int x : massing.porch() ? new int[] {west} : new int[] {west, east}) {
                for (int y = 1; y <= height; y++) {
                    grid.set(x, y, z, Role.MASONRY);
                }
                grid.set(x, height + 1, z, Role.MASONRY_STAIR, x == west ? Facing.EAST : Facing.WEST);
            }
        }
    }

    /**
     * What opens in the walls: the cart doors in the south gable between dressed jambs under a
     * dressed lintel, a lantern on a stone post either side; small windows in the stone at the beat
     * of the long walls and either side of the middle of the north gable, under dressed heads; windows
     * in the upper storey's panels; the loft hatch over the cart doors with the hoist beam over it;
     * the side door onto the porch.
     */
    private static void openings(Grid grid, Massing massing, Doors doors) {
        int south = massing.gz1();
        int north = massing.gz0();
        for (int x = doors.west() - 1; x <= doors.east() + 1; x++) {
            if (!massing.isHallCorner(x, south)) {
                grid.set(x, 1, south, Role.DRESSED);
                grid.set(x, 2, south, Role.DRESSED);
            }
            grid.set(x, 3, south, Role.DRESSED);
        }
        for (int x : new int[] {doors.west() - 2, doors.east() + 2}) {
            grid.set(x, 1, south + 1, Role.DRESSED);
            grid.set(x, 2, south + 1, Role.LANTERN);
        }
        for (int x : new int[] {doors.west(), doors.east()}) {
            grid.set(x, 1, south, Role.DOOR_LOWER, Facing.NORTH);
            grid.set(x, 2, south, Role.DOOR_UPPER, Facing.NORTH);
        }

        for (int z = north + 1; z < south; z++) {
            if (!massing.windowAt(z)) {
                continue;
            }
            for (int x : new int[] {massing.gx0(), massing.gx1()}) {
                stoneWindow(grid, x, z, x == massing.gx0() ? Facing.WEST : Facing.EAST);
            }
        }
        for (int x : new int[] {doors.west() - 1, doors.east() + 1}) {
            if (x > massing.gx0() && x < massing.gx1()) {
                stoneWindow(grid, x, north, Facing.NORTH);
            }
        }
        if (massing.porch()) {
            int side = doors.side();
            grid.set(massing.gx1(), SILL, side, Role.DRESSED);
            grid.set(massing.gx1(), 1, side, Role.DOOR_LOWER, Facing.WEST);
            grid.set(massing.gx1(), 2, side, Role.DOOR_UPPER, Facing.WEST);
        }

        if (massing.framed()) {
            int y = massing.frameSill();
            for (int z = massing.uz0() + 1; z < massing.uz1(); z++) {
                if (massing.bay(z) == BAY / 2) {
                    grid.set(massing.ux0(), y, z, Role.WINDOW, Facing.WEST);
                    grid.set(massing.ux1(), y, z, Role.WINDOW, Facing.EAST);
                }
            }
            // In the gables, one window in the middle of each outer panel, and in the north one's middle too.
            var panels = new ArrayList<Integer>();
            for (int x = massing.ux0(); x <= massing.ux1(); x++) {
                if (x == massing.ux0() || x == massing.ux1() || framesMiddle(massing, x)) {
                    panels.add(x);
                }
            }
            for (int panel = 0; panel + 1 < panels.size(); panel++) {
                int from = panels.get(panel);
                int to = panels.get(panel + 1);
                if (to - from < 2) {
                    continue;
                }
                int x = (from + to) / 2;
                boolean middle = from < doors.west() && to > doors.east();
                if (middle) {
                    // The north gable's middle panel is glazed right across; the south one's holds the hatch.
                    for (int glazed = from + 1; glazed < to; glazed++) {
                        grid.set(glazed, y, massing.uz0(), Role.WINDOW, Facing.NORTH);
                    }
                } else {
                    grid.set(x, y, massing.uz0(), Role.WINDOW, Facing.NORTH);
                    grid.set(x, y, massing.uz1(), Role.WINDOW, Facing.SOUTH);
                }
            }
        }
        hatch(grid, massing, doors);
    }

    /** A small window in the stone with a head of dressed stone over it. */
    private static void stoneWindow(Grid grid, int x, int z, Facing out) {
        grid.set(x, SILL, z, Role.WINDOW, out);
        grid.set(x, SILL + 1, z, Role.DRESSED);
    }

    /**
     * The loft hatch, a pair of gates in the south gable over the cart doors (in the upper storey's
     * wall, or in the gable over the stone), a beam over it and the hoist's beam jutting out above
     * that, where the gable stands tall enough to hold them.
     */
    private static void hatch(Grid grid, Massing massing, Doors doors) {
        int z = massing.uz1();
        int y = massing.framed() ? massing.deck() + 1 : massing.ground() + 2;
        int hoist = y + 2;
        // The hoist's beam keeps a cell of air between it and the verge over it.
        if (Math.min(massing.roofY(doors.west()), massing.roofY(doors.east())) < hoist + 2) {
            return;
        }
        for (int x = doors.west(); x <= doors.east(); x++) {
            grid.set(x, y, z, Role.GATE, Facing.SOUTH);
            grid.set(x, y + 1, z, Role.BEAM);
        }
        int x = massing.roofY(doors.west()) >= massing.roofY(doors.east()) ? doors.west() : doors.east();
        grid.set(x, hoist, z + 1, Role.BEAM);
    }

    /**
     * The flight up to a second floor: straight along the west wall, rising towards the north gable,
     * its top step one of the upper floor's boards. The boards give way over every other step.
     */
    private static List<Cell> stairs(Grid grid, Massing massing) {
        int x = massing.gx0() + 1;
        int deck = massing.deck();
        var steps = new ArrayList<Cell>();
        for (int step = 1; step <= deck; step++) {
            int z = massing.gz0() + 1 + deck - step;
            steps.add(new Cell(x, z));
            grid.set(x, step, z, Role.STEP, Facing.NORTH);
            if (step < deck) {
                grid.set(x, deck, z, Role.CLEAR);
            }
            if (step == 2) {
                // Under the second step there is no room to stand: it rests on a block of the floor's boards.
                grid.set(x, 1, z, Role.FLOOR);
            }
        }
        return steps;
    }

    private static List<Cell> groundRoom(Massing massing) {
        var room = new ArrayList<Cell>();
        for (int z = massing.gz0() + 1; z < massing.gz1(); z++) {
            for (int x = massing.gx0() + 1; x < massing.gx1(); x++) {
                room.add(new Cell(x, z));
            }
        }
        return room;
    }

    private static List<Cell> upperRoom(Massing massing) {
        var room = new ArrayList<Cell>();
        for (int z = massing.uz0() + 1; z < massing.uz1(); z++) {
            for (int x = massing.ux0() + 1; x < massing.ux1(); x++) {
                room.add(new Cell(x, z));
            }
        }
        return room;
    }

    /** What the ground floor keeps clear of stores: the room inside the cart doors, the side door's, the stairs' lane. */
    private static Set<Cell> groundKept(Massing massing, Doors doors, List<Cell> steps) {
        var kept = new LinkedHashSet<Cell>();
        for (int x = massing.gx0() + 1; x < massing.gx1(); x++) {
            for (int z = massing.gz1() - CART_ROOM; z < massing.gz1(); z++) {
                kept.add(new Cell(x, z));
            }
        }
        if (massing.porch()) {
            for (int z = doors.side() - 1; z <= doors.side() + 1; z++) {
                kept.add(new Cell(massing.gx1() - 1, z));
            }
        }
        if (!steps.isEmpty()) {
            // The flight's lane, its foot and the cell before it.
            for (int z = steps.getLast().z(); z <= steps.getFirst().z() + 1; z++) {
                for (int x = massing.gx0() + 1; x < massing.gx1(); x++) {
                    if (x <= steps.getFirst().x() + 1) {
                        kept.add(new Cell(x, z));
                    }
                }
            }
        }
        return kept;
    }

    /** What the upper floor keeps clear: the stairs' well and the landing round their head, the way to the hatch. */
    private static Set<Cell> upperKept(Massing massing, Doors doors, List<Cell> steps) {
        var kept = new LinkedHashSet<Cell>(steps);
        var top = steps.getLast();
        for (var facing : Facing.values()) {
            kept.add(new Cell(top.x() + facing.dx(), top.z() + facing.dz()));
        }
        for (var step : steps) {
            kept.add(new Cell(step.x() - 1, step.z()));
        }
        for (int x = doors.west() - 1; x <= doors.east() + 1; x++) {
            kept.add(new Cell(x, massing.uz1() - 1));
        }
        return kept;
    }

    /**
     * Stores along the long walls of a floor standing at {@code y}: a band against each wall (two
     * deep across a wide hall) of hay stacked up to {@code tallest} high against the wall and lower
     * in front, of barrels, or of both, in runs of two or three with a gap now and then; the aisle
     * between the bands and every {@code kept} cell stay clear. First the lanterns, each on a barrel
     * in the bands, as many as leave no cell of the {@code room} farther than {@link #LIT} from one.
     */
    private static void stock(Grid grid, Massing massing, int y, List<Cell> room, Set<Cell> kept, int tallest,
                              SimRandom random, List<Anchor> anchors) {
        int west = room.stream().mapToInt(Cell::x).min().orElseThrow();
        int east = room.stream().mapToInt(Cell::x).max().orElseThrow();
        int north = room.stream().mapToInt(Cell::z).min().orElseThrow();
        int south = room.stream().mapToInt(Cell::z).max().orElseThrow();
        int across = east - west + 1;
        int deep = y == 1 ? Math.clamp((across - 3) / 2, 1, 2) : 1;
        var band = new ArrayList<Cell>();
        for (int z = north; z <= south; z++) {
            for (int in = 0; in < deep; in++) {
                for (int x : new int[] {west + in, east - in}) {
                    var cell = new Cell(x, z);
                    if (!kept.contains(cell) && grid.role(x, y, z) == Role.CLEAR && grid.role(x, y - 1, z).solid()) {
                        band.add(cell);
                    }
                }
            }
        }
        var used = new LinkedHashSet<Cell>();
        var lanterns = new ArrayList<Cell>();
        while (true) {
            Cell darkest = null;
            int dark = -1;
            for (var cell : room) {
                int distance = lanterns.stream().mapToInt(cell::distanceTo).min().orElse(Integer.MAX_VALUE);
                if (distance > dark) {
                    darkest = cell;
                    dark = distance;
                }
            }
            if (dark <= LIT || darkest == null) {
                break;
            }
            var toward = lanterns.isEmpty() ? new Cell((west + east) / 2, (north + south) / 2) : darkest;
            Cell best = null;
            for (var cell : band) {
                if (!used.contains(cell) && (best == null || cell.distanceTo(toward) < best.distanceTo(toward))) {
                    best = cell;
                }
            }
            if (best == null) {
                break;
            }
            used.add(best);
            lanterns.add(best);
            grid.set(best.x(), y, best.z(), Role.CRATE);
            grid.set(best.x(), y + 1, best.z(), Role.LANTERN);
            anchors.add(new Anchor(Anchor.Kind.LIGHT, best.x(), y + 1, best.z(), Facing.NORTH));
            anchors.add(new Anchor(Anchor.Kind.STORAGE, best.x(), y, best.z(), Facing.NORTH));
        }
        boolean hayed = false;
        for (int x : new int[] {west, east}) {
            int z = north;
            while (z <= south) {
                int run = 2 + random.nextInt(2);
                int drawn = random.nextInt(3);
                // Every floor keeps some hay: until a stack stands, a run is one, whatever was drawn for it.
                int kind = hayed ? drawn : 0;
                for (int along = z; along < z + run && along <= south; along++) {
                    for (int in = 0; in < deep; in++) {
                        int column = x == west ? west + in : east - in;
                        var cell = new Cell(column, along);
                        if (!band.contains(cell) || used.contains(cell)) {
                            continue;
                        }
                        used.add(cell);
                        boolean hay = kind == 0 || (kind == 2 && in == 0);
                        if (hay) {
                            int high = Math.max(1, tallest - in - random.nextInt(2));
                            for (int up = 0; up < high; up++) {
                                grid.set(column, y + up, along, Role.HAY);
                            }
                            hayed = true;
                        } else {
                            grid.set(column, y, along, Role.CRATE);
                            anchors.add(new Anchor(Anchor.Kind.STORAGE, column, y, along, Facing.NORTH));
                        }
                    }
                }
                z += run + (random.nextInt(3) == 0 ? 1 : 0);
            }
        }
    }

    /**
     * Goods waiting on the porch between its posts, one cell in {@link #GOODS_IN}, a lantern on a
     * barrel either side of the side door; the walk along the wall stays clear.
     */
    private static void goods(Grid grid, Massing massing, Doors doors, SimRandom random, List<Anchor> anchors) {
        if (!massing.porch()) {
            return;
        }
        int x = massing.gx1() + 2;
        for (int z = massing.gz0(); z <= massing.gz1(); z++) {
            int pick = random.nextInt(GOODS_IN * 2);
            if (grid.role(x, 1, z) != Role.CLEAR) {
                continue;
            }
            int fromDoor = Math.abs(z - doors.side());
            if (fromDoor == 2) {
                grid.set(x, 1, z, Role.CRATE);
                grid.set(x, 2, z, Role.LANTERN);
                anchors.add(new Anchor(Anchor.Kind.LIGHT, x, 2, z, Facing.NORTH));
            } else if (fromDoor > 2 && pick == 0) {
                grid.set(x, 1, z, Role.HAY);
            } else if (fromDoor > 2 && pick == 1) {
                grid.set(x, 1, z, Role.CRATE);
            }
        }
    }

    /** The plan mirrored across x, across z, or both: cells, facings and anchors alike. */
    private static StructurePlan mirrored(StructurePlan plan, boolean alongX, boolean alongZ) {
        if (!alongX && !alongZ) {
            return plan;
        }
        var grid = plan.grid();
        var out = new Grid(grid.width(), grid.height(), grid.depth());
        for (int y = 0; y < grid.height(); y++) {
            for (int z = 0; z < grid.depth(); z++) {
                for (int x = 0; x < grid.width(); x++) {
                    out.set(alongX ? grid.width() - 1 - x : x, y, alongZ ? grid.depth() - 1 - z : z, grid.role(x, y, z),
                            mirrored(grid.facing(x, y, z), alongX, alongZ));
                }
            }
        }
        var anchors = plan.anchors().stream()
                .map(anchor -> new Anchor(anchor.kind(), alongX ? grid.width() - 1 - anchor.x() : anchor.x(), anchor.y(),
                        alongZ ? grid.depth() - 1 - anchor.z() : anchor.z(), mirrored(anchor.facing(), alongX, alongZ)))
                .toList();
        return new StructurePlan(plan.recipe(), out, mirrored(plan.front(), alongX, alongZ), anchors);
    }

    private static Facing mirrored(Facing facing, boolean alongX, boolean alongZ) {
        return (alongX && facing.dx() != 0) || (alongZ && facing.dz() != 0) ? facing.rotated(2) : facing;
    }
}
