package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.core.building.Facing;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;
import java.util.function.ToIntFunction;

/**
 * A garrison: the compound the village's guards live in. Along its back stands the barracks, a long
 * hall of stone with dressed quoins (and, on two floors, a timber storey over it), its bunks in rows
 * against the long walls, a corner of barrels for the armoury and the lights its rooms need, under a
 * gable roof that overhangs all round. Before its door a covered walkway on posts runs along the
 * yard. The yard is paved and shut in by a low wall (a palisade of logs in a palette of wood, masonry
 * with piers and lanterns in stone or brick), with a gateway between two dressed pillars in the wall
 * across from the barracks. In the corner by the gate rises a lookout tower: a stone shaft on corbels,
 * a platform with merlons between timber posts and a pyramid roof overhanging it, reached by a flight
 * of stone steps along the wall where the yard has room for one. A store shed leans on the side
 * wall, dummies stand for drill, and a lamp post marks where the guards muster.
 *
 * <p>Where the guards are meant to be is given as anchors: the barracks door ({@link
 * Anchor.Kind#ENTRANCE}, the one the checks seal), the bunks, the lights, the muster point in the yard
 * ({@link Anchor.Kind#MUSTER}) and the lookout's platform ({@link Anchor.Kind#LOOKOUT}) when it can be
 * climbed.
 *
 * <p>It is drawn with the barracks along the north and the gate in the south wall, the tower in the
 * south-east corner, then mirrored and turned as the seed and the footprint say: the barracks runs
 * along the shorter side, so that the yard is as deep as the lot allows. Each step draws from its own
 * random stream ({@link Phase}), as the house's do: a garrison given more bunks keeps its walls, its
 * gate and its tower.
 */
public final class GarrisonGenerator implements StructureGenerator {

    public static final String TYPE = "garrison";
    public static final int VERSION = 2;
    /** The shorter side, along which the barracks runs. */
    public static final int MIN_SIZE = 11;
    /** The longer side, from the barracks' back to the gate: less leaves no yard between them and the tower. */
    public static final int MIN_DEPTH = 13;
    public static final int MAX_SIZE = 25;
    public static final int MAX_FLOORS = 2;
    public static final int MIN_BEDS = 2;
    public static final int MAX_BEDS = 12;

    /** The depth of the barracks, walls included: one row of bunks, or two either side of an aisle. */
    static final int NARROW_HALL = 5;
    static final int WIDE_HALL = 7;
    static final int MIN_WALL = 4;
    static final int MAX_WALL = 5;
    static final int UPPER_WALL = 3;
    /** The tower's shaft is this many cells a side. */
    static final int TOWER = 3;
    /** The lowest level of the tower's platform; it stands a little under the barracks' walls' top where those are higher. */
    static final int PLATFORM_LOW = 5;
    /** The open rows of yard at least between the walkway and the tower. */
    static final int YARD_ROWS = 2;
    /** The yard's wall stands this high, its coping included. */
    static final int ENCLOSURE = 3;
    /** A pier with a lantern every this many cells of a masonry wall. */
    static final int PIER_EVERY = 4;
    /** The level of the windows above a floor. */
    private static final int SILL = 2;
    /** A torch's light reaches this far before it is too dim to keep the night's creatures from appearing. */
    static final int LIT = 12;
    private static final int MAX_LIGHTS = 8;
    /** One cell in this many at the foot of the barracks' back wall grows a bush. */
    private static final int BUSH_IN = 3;
    private static final int MAX_DUMMIES = 3;
    private static final int SHED_LENGTH = 4;

    /** How the lookout is climbed: by steps along the east wall, along the south wall, or not at all. */
    enum Climb { EAST, SOUTH, NONE }

    /**
     * The compound as drawn: {@code width} along the barracks, {@code depth} from its back to the
     * gate. The barracks' box spans x from 1 to {@code width - 2} and z from 1 to {@code hall}, its
     * roof one more all round (over the margin and the walkway's first row); the walkway is {@code
     * walk} rows before it; the yard's wall runs on the lines x = 1, x = {@code width - 2} and z =
     * {@code depth - 2}, the outermost ring left to the land and the overhangs. The tower's shaft fills
     * the south-east corner inside the wall's lines.
     */
    private record Compound(int width, int depth, int hall, int walk, int wall, int upper, boolean flat, int platform,
                            boolean palisade, Climb climb, int shed) {

        boolean storeyed() {
            return upper > 0;
        }

        int deck() {
            return wall + 1;
        }

        int top() {
            return storeyed() ? deck() + upper : wall;
        }

        int west() {
            return 1;
        }

        int east() {
            return width - 2;
        }

        int north() {
            return 1;
        }

        int south() {
            return hall;
        }

        boolean inBox(int x, int z) {
            return x >= west() && x <= east() && z >= north() && z <= south();
        }

        boolean isWall(int x, int z) {
            return inBox(x, z) && (x == west() || x == east() || z == north() || z == south());
        }

        boolean isCorner(int x, int z) {
            return (x == west() || x == east()) && (z == north() || z == south());
        }

        boolean isRoom(int x, int z) {
            return inBox(x, z) && !isWall(x, z);
        }

        boolean isRoom(Cell cell) {
            return isRoom(cell.x(), cell.z());
        }

        /** Whether the cell lies under the barracks' roof: the box, and its eaves and verges where it slopes. */
        boolean underRoof(int x, int z) {
            return flat ? inBox(x, z) : z <= south() + 1;
        }

        int ridgeRow() {
            return (hall + 1) / 2;
        }

        /** The level of the roof over row {@code z}: it steps up by one from the eaves to the ridge. */
        int roofY(int z) {
            if (flat) {
                return top() + 1;
            }
            int in = Math.min(z, hall + 1 - z);
            return top() + in - 1 + (z == ridgeRow() ? 0 : 1);
        }

        int ridgeY() {
            return roofY(ridgeRow());
        }

        /** Whether the walkway's first row is roofed by the barracks' own eaves (one floor, sloped). */
        boolean eavesOverWalk() {
            return !flat && !storeyed();
        }

        /** The level of the walkway's roof over its row {@code z}: a step lower each row out from the barracks. */
        int walkRoof(int z) {
            return (storeyed() ? deck() : top()) - (z - south() - 1);
        }

        boolean inWalk(int x, int z) {
            return x > west() && x < east() && z > south() && z <= south() + walk;
        }

        /** The row of the walkway's posts, the farthest from the barracks. */
        int walkFront() {
            return south() + walk;
        }

        /** The line of the yard's south wall, the one with the gate. */
        int front() {
            return depth - 2;
        }

        boolean inYard(int x, int z) {
            return x > west() && x < east() && z > south() && z < front();
        }

        boolean inTower(int x, int z) {
            return x >= east() - TOWER + 1 && x <= east() && z >= front() - TOWER + 1 && z <= front();
        }

        boolean isEnclosure(int x, int z) {
            boolean sides = (x == west() || x == east()) && z > south() && z <= front();
            return (sides || (z == front() && x >= west() && x <= east())) && !inTower(x, z);
        }

        int towerWest() {
            return east() - TOWER + 1;
        }

        int towerNorth() {
            return front() - TOWER + 1;
        }

        int towerMidX() {
            return towerWest() + 1;
        }

        int towerMidZ() {
            return towerNorth() + 1;
        }

        /** The steps up to the lookout, the lowest first; each rises one above the last. */
        List<Cell> steps() {
            var steps = new ArrayList<Cell>();
            for (int k = 1; k < platform; k++) {
                switch (climb) {
                    case EAST -> steps.add(new Cell(towerMidX(), towerNorth() - platform + k));
                    case SOUTH -> steps.add(new Cell(towerWest() - platform + k, towerMidZ()));
                    case NONE -> {
                        return List.of();
                    }
                }
            }
            return steps;
        }

        /** The cell of the yard before the first step. */
        Optional<Cell> approach() {
            return switch (climb) {
                case EAST -> Optional.of(new Cell(towerMidX(), towerNorth() - platform));
                case SOUTH -> Optional.of(new Cell(towerWest() - platform, towerMidZ()));
                case NONE -> Optional.empty();
            };
        }

        /** The way up the steps. */
        Facing climbing() {
            return climb == Climb.SOUTH ? Facing.EAST : Facing.SOUTH;
        }

        /** The cell of the platform's edge the steps come up to. */
        Optional<Cell> arrival() {
            return switch (climb) {
                case EAST -> Optional.of(new Cell(towerMidX(), towerNorth()));
                case SOUTH -> Optional.of(new Cell(towerWest(), towerMidZ()));
                case NONE -> Optional.empty();
            };
        }

        /** The westmost and eastmost cells the gate may take in the south wall: clear of the tower and its steps. */
        int gateWest() {
            return west() + 2;
        }

        int gateEast() {
            return climb == Climb.SOUTH ? Math.min(towerWest() - 2, towerWest() - platform) : towerWest() - 2;
        }

        boolean inShed(int x, int z) {
            return shed > 0 && x > west() && x <= west() + 2 && z > shedNorth() - 1 && z < shedNorth() + shed;
        }

        int shedNorth() {
            return walkFront() + 1;
        }

        Compound withoutShed() {
            return new Compound(width, depth, hall, walk, wall, upper, flat, platform, palisade, climb, 0);
        }

        int height() {
            int tower = flat ? platform + 3 : platform + 6;
            return Math.max(ridgeY() + 2, Math.max(tower, ENCLOSURE + 3));
        }
    }

    private record Cell(int x, int z) {

        Cell towards(Facing facing) {
            return new Cell(x + facing.dx(), z + facing.dz());
        }

        int distanceTo(Cell other) {
            return Math.abs(x - other.x) + Math.abs(z - other.z);
        }
    }

    private record Bed(Cell foot, Facing facing) {

        Cell head() {
            return foot.towards(facing);
        }

        boolean on(Cell cell) {
            return cell.equals(foot) || cell.equals(head());
        }
    }

    /** The stairs inside: from {@code approach} on the ground, a step up at each cell of {@code steps}, the last at the deck. */
    private record Flight(Cell approach, List<Cell> steps, Facing up) {

        Cell top() {
            return steps.getLast();
        }
    }

    /** Where the gate is: its cells along the south wall, from {@code first} to {@code last}. */
    private record Gate(int first, int last) {
    }

    /**
     * One floor of the barracks as it is furnished, as a house's storey is: where nothing can be
     * walked ({@code shut}), where nothing may stand in the way ({@code kept}), its bunks, its
     * barrels and its lights.
     */
    private static final class Storey {

        private final Compound compound;
        private final int y;
        private final Cell from;
        private final List<Cell> shut;
        private final List<Cell> kept;
        private final List<Bed> beds = new ArrayList<>();
        private final List<Cell> barrels = new ArrayList<>();
        private final List<Cell> lights = new ArrayList<>();

        Storey(Compound compound, int y, Cell from, List<Cell> shut, List<Cell> kept) {
            this.compound = compound;
            this.y = y;
            this.from = from;
            this.shut = shut;
            this.kept = kept;
        }

        private boolean bedOn(Cell cell) {
            return beds.stream().anyMatch(bed -> bed.on(cell));
        }

        private boolean free(Cell cell) {
            return compound.isRoom(cell) && !shut.contains(cell) && !kept.contains(cell) && !cell.equals(from)
                    && !bedOn(cell) && !barrels.contains(cell) && !lights.contains(cell);
        }

        private boolean walkable(Cell cell) {
            return compound.isRoom(cell) && !shut.contains(cell) && !bedOn(cell) && !barrels.contains(cell);
        }

        private int dark(Cell cell) {
            return lights.stream().mapToInt(cell::distanceTo).min().orElse(Integer.MAX_VALUE);
        }

        private boolean[] reached() {
            var reached = new boolean[compound.width() * compound.depth()];
            var queue = new ArrayDeque<Cell>();
            reached[from.z() * compound.width() + from.x()] = true;
            queue.add(from);
            while (!queue.isEmpty()) {
                var cell = queue.poll();
                for (var side : Facing.values()) {
                    var next = cell.towards(side);
                    if (walkable(next) && !reached[next.z() * compound.width() + next.x()]) {
                        reached[next.z() * compound.width() + next.x()] = true;
                        queue.add(next);
                    }
                }
            }
            return reached;
        }

        /** Whether one still walks to every cell kept free and to a cell beside every bunk and every barrel. */
        private boolean sound() {
            var reached = reached();
            for (var cell : kept) {
                if (!reached[cell.z() * compound.width() + cell.x()]) {
                    return false;
                }
            }
            var reachable = new ArrayList<List<Cell>>();
            beds.forEach(bed -> reachable.add(List.of(bed.foot(), bed.head())));
            barrels.forEach(barrel -> reachable.add(List.of(barrel)));
            for (var thing : reachable) {
                boolean beside = false;
                for (var cell : thing) {
                    for (var side : Facing.values()) {
                        var next = cell.towards(side);
                        beside |= compound.isRoom(next) && reached[next.z() * compound.width() + next.x()];
                    }
                }
                if (!beside) {
                    return false;
                }
            }
            return true;
        }

        /**
         * Puts one more bunk: its head against a wall, the long walls first so the bunks stand in rows
         * as a barracks has them, as far from the way in as the room allows, none cut off by it.
         * False if the room takes no more.
         */
        boolean addBed(SimRandom random) {
            var best = new ArrayList<Bed>();
            int bestScore = Integer.MIN_VALUE;
            for (int z = compound.north() + 1; z < compound.south(); z++) {
                for (int x = compound.west() + 1; x < compound.east(); x++) {
                    for (var facing : Facing.values()) {
                        var bed = new Bed(new Cell(x, z), facing);
                        var head = bed.head();
                        if (!free(bed.foot()) || !free(head) || compound.isRoom(head.towards(facing))) {
                            continue;
                        }
                        beds.add(bed);
                        boolean fits = sound();
                        beds.removeLast();
                        if (!fits) {
                            continue;
                        }
                        // In a row along a long wall, beside the last bunk where there is one.
                        boolean row = facing.dx() == 0;
                        boolean neighbour = beds.stream().anyMatch(other -> other.facing() == facing
                                && other.foot().distanceTo(bed.foot()) == 1);
                        int score = 2 * head.distanceTo(from) + (row ? 100 : 0) + (neighbour ? 4 : 0);
                        if (score > bestScore) {
                            best.clear();
                            bestScore = score;
                        }
                        if (score == bestScore) {
                            best.add(bed);
                        }
                    }
                }
            }
            if (best.isEmpty()) {
                return false;
            }
            beds.add(best.get(random.nextInt(best.size())));
            return true;
        }

        /** The armoury: barrels against the walls at the far end of the room, as many as leave every bunk reachable. */
        void addBarrels(int wanted) {
            for (int placed = 0; placed < wanted; placed++) {
                Cell best = null;
                for (int z = compound.north() + 1; z < compound.south(); z++) {
                    for (int x = compound.west() + 1; x < compound.east(); x++) {
                        var cell = new Cell(x, z);
                        boolean byWall = false;
                        for (var side : Facing.values()) {
                            byWall |= !compound.isRoom(cell.towards(side));
                        }
                        if (!byWall || !free(cell) || (best != null && cell.distanceTo(from) <= best.distanceTo(from))) {
                            continue;
                        }
                        barrels.add(cell);
                        boolean fits = sound();
                        barrels.removeLast();
                        if (fits) {
                            best = cell;
                        }
                    }
                }
                if (best == null) {
                    return;
                }
                barrels.add(best);
            }
        }

        /** The lights, as in a house: one in a free corner far from the first bunk, then one wherever the room is still dark. */
        boolean addLights() {
            var away = beds.isEmpty() ? from : beds.getFirst().head();
            Cell best = null;
            for (int z : new int[] {compound.north() + 1, compound.south() - 1}) {
                for (int x : new int[] {compound.west() + 1, compound.east() - 1}) {
                    var corner = new Cell(x, z);
                    if (free(corner) && (best == null || corner.distanceTo(away) > best.distanceTo(away))) {
                        best = corner;
                    }
                }
            }
            if (best == null) {
                best = farthest(cell -> cell.distanceTo(away), true);
            }
            if (best == null) {
                return false;
            }
            lights.add(best);
            for (int more = 0; more < MAX_LIGHTS - 1; more++) {
                var darkest = farthest(this::dark, false);
                var next = farthest(this::dark, true);
                if (darkest == null || dark(darkest) <= LIT || next == null) {
                    break;
                }
                lights.add(next);
            }
            return true;
        }

        private Cell farthest(ToIntFunction<Cell> distance, boolean freeOnly) {
            Cell best = null;
            for (int z = compound.north() + 1; z < compound.south(); z++) {
                for (int x = compound.west() + 1; x < compound.east(); x++) {
                    var cell = new Cell(x, z);
                    if ((freeOnly ? free(cell) : compound.isRoom(cell))
                            && (best == null || distance.applyAsInt(cell) > distance.applyAsInt(best))) {
                        best = cell;
                    }
                }
            }
            return best;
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
            return new Outcome.Inviable(Phase.PROGRAM, "not a garrison of version " + VERSION);
        }
        var palette = Palettes.find(recipe.palette());
        if (palette.isEmpty()) {
            return new Outcome.Inviable(Phase.PROGRAM, "no palette " + recipe.palette());
        }
        if (recipe.floors() > MAX_FLOORS || recipe.beds() < MIN_BEDS || recipe.beds() > MAX_BEDS) {
            return new Outcome.Inviable(Phase.PROGRAM, "a garrison has up to " + MAX_FLOORS + " floors and " + MIN_BEDS
                    + " to " + MAX_BEDS + " bunks");
        }
        if (Math.min(recipe.width(), recipe.depth()) < MIN_SIZE || Math.max(recipe.width(), recipe.depth()) < MIN_DEPTH
                || Math.max(recipe.width(), recipe.depth()) > MAX_SIZE) {
            return new Outcome.Inviable(Phase.MASSING, "a garrison is " + MIN_SIZE + " to " + MAX_SIZE + " a side, "
                    + MIN_DEPTH + " at least one way");
        }
        var mass = Phase.MASSING.random(recipe.seed());
        // The barracks runs along the shorter side, so the yard gets the depth; a square lot takes either.
        boolean squareTurn = mass.nextInt(2) == 1;
        boolean turned = recipe.width() > recipe.depth() || (recipe.width() == recipe.depth() && squareTurn);
        int width = turned ? recipe.depth() : recipe.width();
        int depth = turned ? recipe.width() : recipe.depth();
        int wall = MIN_WALL + mass.nextInt(MAX_WALL - MIN_WALL + 1);
        boolean towerWest = mass.nextInt(2) == 1;
        boolean gateNorth = mass.nextInt(2) == 1;
        boolean flat = palette.get().flatRoofed();
        boolean palisade = !recipe.palette().endsWith("_stone") && !recipe.palette().endsWith("_brick");
        int upper = recipe.floors() < 2 ? 0 : UPPER_WALL;

        // A row of bunks along the back wall holds about the room's length less its corners (less the
        // stairs' well too, on two floors); more than that on a floor and the barracks is two rows deep,
        // with the aisle between.
        int perFloor = (recipe.beds() + recipe.floors() - 1) / recipe.floors();
        int row = width - 4 - (recipe.floors() > 1 ? wall + 2 : 2);
        int hall = perFloor <= row ? NARROW_HALL : WIDE_HALL;
        if (!roomy(depth, hall)) {
            return new Outcome.Inviable(Phase.MASSING, "no room for a yard before a barracks " + hall + " deep");
        }
        var mirrors = new boolean[] {turned, towerWest, gateNorth};
        var built = build(recipe, compound(width, depth, hall, wall, flat, palisade, upper), mirrors);
        // A narrow barracks its bunks do not fit after all: two rows deep, where the yard can spare it.
        boolean crowded = built instanceof Outcome.Inviable inviable
                && (inviable.phase() == Phase.INTERIOR || inviable.phase() == Phase.STAIRS);
        if (crowded && hall == NARROW_HALL && roomy(depth, WIDE_HALL)) {
            return build(recipe, compound(width, depth, WIDE_HALL, wall, flat, palisade, upper), mirrors);
        }
        return built;
    }

    /** Whether a barracks this deep leaves the tower clear of its walkway, a little yard between. */
    private static boolean roomy(int depth, int hall) {
        return depth - TOWER - 2 - (hall + walk(depth, hall)) >= YARD_ROWS;
    }

    private static int walk(int depth, int hall) {
        return depth >= hall + 10 ? 2 : 1;
    }

    private static Compound compound(int width, int depth, int hall, int wall, boolean flat, boolean palisade, int upper) {
        int walk = walk(depth, hall);
        // The lookout stands over the barracks: its platform about at the walls' top, over a flat roof's battlements.
        int top = upper > 0 ? wall + 1 + upper : wall;
        int platform = flat ? top + 1 : Math.max(PLATFORM_LOW, top - 1);
        var draft = new Compound(width, depth, hall, walk, wall, upper, flat, platform, palisade, Climb.NONE, 0);
        Climb climb = Climb.NONE;
        if (draft.towerNorth() - platform > draft.walkFront()) {
            climb = Climb.EAST;
        } else if (draft.towerWest() - platform > draft.west()
                && Math.min(draft.towerWest() - 2, draft.towerWest() - platform) >= draft.gateWest()) {
            climb = Climb.SOUTH;
        }
        // A store shed against the west wall, where the yard is wide and deep enough to spare it.
        // It keeps a row clear before the south wall, the way along it to the gate and the steps.
        int shedRoom = draft.front() - 2 - (draft.walkFront() + 1);
        int shed = width >= 13 && shedRoom >= 2 ? Math.min(SHED_LENGTH, shedRoom) : 0;
        return new Compound(width, depth, hall, walk, wall, upper, flat, platform, palisade, climb, shed);
    }

    /** The compound drawn and checked, then mirrored and turned as {@code mirrors} says: turned, tower west, gate north. */
    private static Outcome build(StructureRecipe recipe, Compound compound, boolean[] mirrors) {
        boolean turned = mirrors[0];
        boolean towerWest = mirrors[1];
        boolean gateNorth = mirrors[2];
        var facade = Phase.FACADE.random(recipe.seed());
        var door = door(compound, facade);
        var gate = gate(compound, facade);
        if (gate.isEmpty()) {
            return new Outcome.Inviable(Phase.FACADE, "no room for a gate");
        }
        var inside = door.towards(Facing.NORTH);

        Optional<Flight> flight = Optional.empty();
        if (compound.storeyed()) {
            flight = flight(compound, inside, Phase.STAIRS.random(recipe.seed()));
            if (flight.isEmpty()) {
                return new Outcome.Inviable(Phase.STAIRS, "no room for the stairs");
            }
        }
        var storeys = new ArrayList<Storey>();
        storeys.add(new Storey(compound, 1, inside, flight.map(Flight::steps).orElse(List.of()),
                flight.map(found -> List.of(found.approach())).orElse(List.of())));
        flight.ifPresent(found -> storeys.add(upstairs(compound, found)));

        var interior = Phase.INTERIOR.random(recipe.seed());
        int placed = 0;
        for (var storey : storeys.reversed()) {
            while (placed < recipe.beds() && storey.addBed(interior)) {
                placed++;
            }
        }
        if (placed < recipe.beds()) {
            return new Outcome.Inviable(Phase.INTERIOR, "no place for " + recipe.beds() + " bunks");
        }
        storeys.getFirst().addBarrels(compound.width() >= 17 ? 3 : 2);
        if (!storeys.getFirst().addLights()) {
            return new Outcome.Inviable(Phase.INTERIOR, "no room left to stand in");
        }
        storeys.stream().skip(1).forEach(Storey::addLights);

        var grid = new Grid(compound.width(), compound.height(), compound.depth());
        var trim = Phase.TRIM.random(recipe.seed());
        barracks(grid, compound, door, flight, trim);
        walkway(grid, compound, door);
        // Dressing that needs the walkway's air settled: the shutters under it, the ledge beside its roof.
        shutters(grid, compound, SILL);
        if (compound.storeyed() && !compound.flat()) {
            ledge(grid, compound);
        }
        enclosure(grid, compound, gate.get());
        shed(grid, compound);
        tower(grid, compound);
        for (var storey : storeys) {
            for (var bed : storey.beds) {
                grid.set(bed.foot().x(), storey.y, bed.foot().z(), Role.BED_FOOT, bed.facing());
                grid.set(bed.head().x(), storey.y, bed.head().z(), Role.BED_HEAD, bed.facing());
            }
            for (var barrel : storey.barrels) {
                grid.set(barrel.x(), storey.y, barrel.z(), Role.CRATE);
            }
            for (var light : storey.lights) {
                grid.set(light.x(), storey.y, light.z(), Role.LIGHT);
            }
        }
        var gateIn = new Cell((gate.get().first() + gate.get().last()) / 2, compound.front() - 1);
        var targets = new ArrayList<Cell>();
        targets.add(door.towards(Facing.SOUTH));
        compound.approach().ifPresent(targets::add);
        var muster = muster(grid, compound, gateIn, targets);
        if (muster.isEmpty()) {
            // A shed in the way: the same compound without it.
            return compound.shed() > 0 ? build(recipe, compound.withoutShed(), mirrors)
                    : new Outcome.Inviable(Phase.TRIM, "the yard is cut off from the gate");
        }
        targets.add(muster.get());
        drill(grid, compound, gateIn, targets, muster.get(), trim);

        var anchors = new ArrayList<Anchor>();
        anchors.add(new Anchor(Anchor.Kind.ENTRANCE, door.x(), 1, door.z(), Facing.SOUTH));
        for (var storey : storeys) {
            for (var bed : storey.beds) {
                anchors.add(new Anchor(Anchor.Kind.BED, bed.foot().x(), storey.y, bed.foot().z(), bed.facing()));
            }
        }
        for (var storey : storeys) {
            for (var light : storey.lights) {
                anchors.add(new Anchor(Anchor.Kind.LIGHT, light.x(), storey.y, light.z(), Facing.NORTH));
            }
        }
        anchors.add(new Anchor(Anchor.Kind.MUSTER, muster.get().x(), 1, muster.get().z(), Facing.NORTH));
        if (compound.climb() != Climb.NONE) {
            anchors.add(new Anchor(Anchor.Kind.LOOKOUT, compound.towerMidX(), compound.platform() + 1, compound.towerMidZ(),
                    Facing.SOUTH));
        }

        var front = Facing.SOUTH;
        if (towerWest) {
            grid = mirrorX(grid);
            anchors.replaceAll(anchor -> mirrorX(anchor, compound.width()));
        }
        if (gateNorth) {
            grid = mirrorZ(grid);
            anchors.replaceAll(anchor -> mirrorZ(anchor, compound.depth()));
            front = Facing.NORTH;
        }
        var plan = turned
                ? new StructurePlan(recipe, grid.transposed(), Grid.transposed(front),
                        anchors.stream().map(Anchor::transposed).toList())
                : new StructurePlan(recipe, grid, front, anchors);
        var flaws = VoxelValidator.check(plan, List.of(AgentProfile.VILLAGER, AgentProfile.PLAYER));
        if (!flaws.isEmpty()) {
            return new Outcome.Inviable(Phase.VOXEL, flaws.getFirst().toString());
        }
        // Sound as it stands; then what furnishes its rooms, which leaves it so.
        return new Outcome.Built(Furnishing.furnish(plan, Furnishing.Use.GARRISON, Phase.FURNISHING.random(recipe.seed())));
    }

    /** The barracks door: in the middle of its yard wall, or one aside where the wall is long enough. */
    private static Cell door(Compound compound, SimRandom random) {
        int cells = compound.east() - compound.west() - 1;
        var choices = new TreeSet<Integer>(List.of((cells - 1) / 2, cells / 2));
        if (cells >= 7) {
            choices.add((cells - 1) / 2 - 1);
            choices.add(cells / 2 + 1);
        }
        int along = compound.west() + 1 + List.copyOf(choices).get(random.nextInt(choices.size()));
        return new Cell(along, compound.south());
    }

    /** The gate: two leaves where the wall has room for them and their pillars, one otherwise, in the middle of its span. */
    private static Optional<Gate> gate(Compound compound, SimRandom random) {
        int west = compound.gateWest();
        int east = compound.gateEast();
        int span = east - west + 1;
        if (span < 1) {
            return Optional.empty();
        }
        int leaves = span >= 2 ? 2 : 1;
        int first = west + (span - leaves) / 2;
        // An odd span leaves a cell either side to choose from.
        if ((span - leaves) % 2 == 1 && random.nextInt(2) == 1) {
            first++;
        }
        return Optional.of(new Gate(first, first + leaves - 1));
    }

    /** The stairs to the upper floor, as a house's: a straight flight along a wall, its foot reachable from the door. */
    private static Optional<Flight> flight(Compound compound, Cell inside, SimRandom random) {
        var fitting = new ArrayList<Flight>();
        for (var up : Facing.values()) {
            boolean alongZ = up.dx() == 0;
            int[] lines = alongZ ? new int[] {compound.west() + 1, compound.east() - 1}
                    : new int[] {compound.north() + 1, compound.south() - 1};
            int first = alongZ ? compound.north() + 1 : compound.west() + 1;
            int last = alongZ ? compound.south() - 1 : compound.east() - 1;
            for (int line : lines) {
                for (int start = first; start <= last; start++) {
                    var approach = alongZ ? new Cell(line, start) : new Cell(start, line);
                    var steps = new ArrayList<Cell>();
                    var cell = approach;
                    boolean fits = compound.isRoom(approach);
                    for (int step = 0; step < compound.deck() && fits; step++) {
                        cell = cell.towards(up);
                        fits = compound.isRoom(cell) && !cell.equals(inside);
                        steps.add(cell);
                    }
                    if (fits) {
                        var found = new Flight(approach, List.copyOf(steps), up);
                        var ground = new Storey(compound, 1, inside, found.steps(), List.of());
                        if (ground.reached()[approach.z() * compound.width() + approach.x()]) {
                            fitting.add(found);
                        }
                    }
                }
            }
        }
        return fitting.isEmpty() ? Optional.empty() : Optional.of(fitting.get(random.nextInt(fitting.size())));
    }

    private static Storey upstairs(Compound compound, Flight flight) {
        var top = flight.top();
        var well = flight.steps().subList(0, flight.steps().size() - 1);
        var landing = new ArrayList<Cell>();
        for (var side : Facing.values()) {
            var beside = top.towards(side);
            if (compound.isRoom(beside) && !well.contains(beside)) {
                landing.add(beside);
            }
        }
        return new Storey(compound, compound.deck() + 1, top, well, landing);
    }

    /**
     * The barracks' body: stone walls with dressed quoins on a stone footing, a plate or a band of
     * the frame's wood, a timber storey over them where there are two floors, the gables in planks,
     * the roof overhanging every wall (flat behind battlements in a palette that builds flat), a
     * chimney in the back wall, windows on the beat, the stairs and the door.
     */
    private static void barracks(Grid grid, Compound compound, Cell door, Optional<Flight> flight, SimRandom trim) {
        for (int z = 0; z < compound.depth(); z++) {
            for (int x = 0; x < compound.width(); x++) {
                Role ground = compound.inBox(x, z) ? compound.isWall(x, z) ? Role.PLINTH : Role.FLOOR
                        : compound.inWalk(x, z) ? Role.DECK
                        : compound.inYard(x, z) ? Role.PAVING
                        : compound.isEnclosure(x, z) || compound.inTower(x, z) ? Role.PLINTH
                        : Role.GROUND;
                grid.set(x, 0, z, ground);
                if (!compound.underRoof(x, z)) {
                    continue;
                }
                int roof = compound.roofY(z);
                boolean wall = compound.isWall(x, z);
                boolean corner = compound.isCorner(x, z);
                boolean gableEnd = x == compound.west() || x == compound.east();
                for (int y = 1; y < roof; y++) {
                    Role role;
                    if (wall && y <= compound.top()) {
                        role = bodyRole(compound, x, z, y, corner);
                    } else if (wall && gableEnd) {
                        role = Role.GABLE;
                    } else if (compound.inBox(x, z)) {
                        role = compound.storeyed() && y == compound.deck() ? Role.FLOOR : Role.CLEAR;
                    } else {
                        role = Role.CLEAR;
                    }
                    grid.set(x, y, z, role);
                }
                if (compound.flat()) {
                    grid.set(x, roof, z, Role.RIDGE);
                    // Battlements round the flat roof: a merlon every other cell of its edge.
                    if (wall && (x + z) % 2 == 0) {
                        grid.set(x, roof + 1, z, Role.PARAPET);
                    }
                } else if (z == compound.ridgeRow()) {
                    grid.set(x, roof, z, Role.RIDGE);
                } else {
                    grid.set(x, roof, z, Role.ROOF, z < compound.ridgeRow() ? Facing.SOUTH : Facing.NORTH);
                }
            }
        }
        windows(grid, compound, SILL);
        if (compound.storeyed()) {
            windows(grid, compound, compound.deck() + SILL);
        }
        attic(grid, compound);
        chimney(grid, compound, trim);
        flight.ifPresent(found -> {
            for (int step = 0; step < found.steps().size(); step++) {
                var cell = found.steps().get(step);
                grid.set(cell.x(), compound.deck(), cell.z(), Role.CLEAR);
                grid.set(cell.x(), step + 1, cell.z(), Role.STEP, found.up());
                if (step == 1) {
                    grid.set(cell.x(), 1, cell.z(), Role.FLOOR);
                }
            }
        });
        grid.set(door.x(), 1, door.z(), Role.DOOR_LOWER, Facing.NORTH);
        grid.set(door.x(), 2, door.z(), Role.DOOR_UPPER, Facing.NORTH);
        bushes(grid, compound, trim);
    }

    /** A cell of the barracks' walls: stone below, with quoins; a band at the deck; studded timber above; a plate on top. */
    private static Role bodyRole(Compound compound, int x, int z, int y, boolean corner) {
        if (y <= compound.wall()) {
            if (corner) {
                return Role.DRESSED;
            }
            boolean plate = !compound.storeyed() && y == compound.top() && y != SILL;
            return plate ? Role.BEAM : Role.MASONRY;
        }
        if (y == compound.deck()) {
            return Role.BEAM;
        }
        // The timber storey: a post at each corner and every third cell, planks between.
        int along = z == compound.north() || z == compound.south() ? x - compound.west() : z - compound.north();
        if (corner || along % 3 == 0) {
            return Role.POST;
        }
        return y == compound.top() && y != compound.deck() + SILL ? Role.BEAM : Role.GABLE;
    }

    private static void windows(Grid grid, Compound compound, int y) {
        int across = compound.east() - compound.west() - 1;
        for (int cell = 1; cell <= across; cell++) {
            if (onTheBeat(cell, across)) {
                window(grid, compound.west() + cell, y, compound.north(), Facing.NORTH);
                window(grid, compound.west() + cell, y, compound.south(), Facing.SOUTH);
            }
        }
        int along = compound.south() - compound.north() - 1;
        for (int cell = 1; cell <= along; cell++) {
            if (onTheBeat(cell, along) || along == 3 && cell == 2) {
                window(grid, compound.west(), y, compound.north() + cell, Facing.WEST);
                window(grid, compound.east(), y, compound.north() + cell, Facing.EAST);
            }
        }
    }

    /** A window, where the timber storey's stud does not stand. */
    private static void window(Grid grid, int x, int y, int z, Facing out) {
        if (grid.role(x, y, z) != Role.POST) {
            grid.set(x, y, z, Role.WINDOW, out);
        }
    }

    /** A small window high in each gable that stands tall enough over the walls. */
    private static void attic(Grid grid, Compound compound) {
        if (compound.flat() || compound.ridgeY() - compound.top() < 3) {
            return;
        }
        int y = compound.top() + 1;
        grid.set(compound.west(), y, compound.ridgeRow(), Role.WINDOW, Facing.WEST);
        grid.set(compound.east(), y, compound.ridgeRow(), Role.WINDOW, Facing.EAST);
    }

    /** The hearth's stack, in the back wall between two windows, standing over the ridge. None under a flat roof. */
    private static void chimney(Grid grid, Compound compound, SimRandom random) {
        if (compound.flat()) {
            return;
        }
        int across = compound.east() - compound.west() - 1;
        var places = new ArrayList<Integer>();
        for (int cell = 2; cell <= across - 1; cell++) {
            if (!onTheBeat(cell, across)) {
                places.add(compound.west() + cell);
            }
        }
        if (places.isEmpty()) {
            return;
        }
        int x = places.get(random.nextInt(places.size()));
        for (int y = 1; y <= compound.ridgeY() + 1; y++) {
            grid.set(x, y, compound.north(), Role.CHIMNEY);
        }
    }

    /** Shutters folded back beside the ground floor's windows in the long walls. */
    private static void shutters(Grid grid, Compound compound, int y) {
        for (int x = 0; x < grid.width(); x++) {
            for (int z : new int[] {compound.north(), compound.south()}) {
                if (grid.role(x, y, z) != Role.WINDOW) {
                    continue;
                }
                var out = grid.facing(x, y, z);
                for (var aside : new Facing[] {out.rotated(1), out.rotated(3)}) {
                    int sx = x + out.dx() + aside.dx();
                    int sz = z + out.dz() + aside.dz();
                    var beside = grid.role(x + aside.dx(), y, z + aside.dz());
                    boolean plain = beside == Role.MASONRY || beside == Role.DRESSED;
                    if (plain && grid.holds(sx, y, sz) && grid.role(sx, y, sz) == Role.CLEAR) {
                        grid.set(sx, y, sz, Role.SHUTTER, out);
                    }
                }
            }
        }
    }

    /** A ledge round the walls at the upper floor's level, in the air the overhang keeps: the floor shows outside. */
    private static void ledge(Grid grid, Compound compound) {
        int y = compound.deck();
        for (int z = 0; z <= compound.south() + 1; z++) {
            for (int x = 0; x < compound.width(); x++) {
                boolean ring = !compound.inBox(x, z) && z >= compound.north() - 1 && z <= compound.south() + 1;
                boolean byChimney = false;
                for (var side : Facing.values()) {
                    byChimney |= grid.role(x + side.dx(), y, z + side.dz()) == Role.CHIMNEY;
                }
                if (ring && !byChimney && grid.role(x, y, z) == Role.CLEAR) {
                    grid.set(x, y, z, Role.LEDGE);
                }
            }
        }
    }

    /** Bushes at the foot of the back wall, in the shelter of the eaves; never by the quoins. */
    private static void bushes(Grid grid, Compound compound, SimRandom random) {
        if (compound.flat()) {
            return;
        }
        for (int x = compound.west() + 1; x < compound.east(); x++) {
            boolean byStack = grid.role(x, 1, compound.north()) == Role.CHIMNEY;
            if (random.nextInt(BUSH_IN) == 0 && !byStack) {
                grid.set(x, 1, compound.north() - 1, Role.BUSH);
            }
        }
    }

    /**
     * The covered walkway before the barracks: boards on the land, posts at its front at a beat of
     * three, a rail between them but for the way to the door, under the barracks' eaves and a roof of
     * its own leaning on the wall.
     */
    private static void walkway(Grid grid, Compound compound, Cell door) {
        int front = compound.walkFront();
        // Posts at both ends and evenly between, no more than three apart.
        int first = compound.west() + 1;
        int span = compound.east() - 1 - first;
        int bays = Math.max(1, (span + 2) / 3);
        var posts = new TreeSet<Integer>();
        for (int bay = 0; bay <= bays; bay++) {
            posts.add(first + Math.round((float) bay * span / bays));
        }
        for (int z = compound.south() + 1; z <= front; z++) {
            int level = compound.walkRoof(z);
            boolean eaves = z == compound.south() + 1 && compound.eavesOverWalk();
            for (int x = compound.west() + 1; x < compound.east(); x++) {
                boolean post = z == front && posts.contains(x) && Math.abs(x - door.x()) > 1;
                boolean rail = z == front && Math.abs(x - door.x()) > 1;
                for (int y = 1; y < level; y++) {
                    grid.set(x, y, z, post ? Role.POST : y == 1 && rail ? Role.RAIL : Role.CLEAR);
                }
                if (!eaves) {
                    grid.set(x, level, z, Role.AWNING, Facing.NORTH);
                }
            }
        }
    }

    /**
     * The yard's wall. A palisade of logs, every other one a log higher, in a palette of wood;
     * elsewhere masonry under a coping of wall blocks, with a pier of the frame's wood and a lantern
     * on it every {@link #PIER_EVERY} cells. The gate between two dressed pillars, each with its
     * lantern, under a lintel.
     */
    private static void enclosure(Grid grid, Compound compound, Gate gate) {
        for (int z = compound.south() + 1; z <= compound.front(); z++) {
            for (int x = compound.west(); x <= compound.east(); x++) {
                if (!compound.isEnclosure(x, z)) {
                    continue;
                }
                // Count along the wall from the barracks round to the gate, so piers keep their beat at the corners.
                int along = x == compound.west() || x == compound.east() ? z - compound.south() : x - compound.west();
                boolean pier = !compound.palisade() && along % PIER_EVERY == 0;
                for (int y = 1; y <= ENCLOSURE; y++) {
                    Role role;
                    if (compound.palisade()) {
                        role = Role.POST;
                    } else if (pier) {
                        role = Role.POST;
                    } else {
                        role = y == ENCLOSURE ? Role.PARAPET : Role.WALL;
                    }
                    grid.set(x, y, z, role);
                }
                // Over the wall the barracks' eaves may already lie: they stay.
                boolean free = grid.role(x, ENCLOSURE + 1, z).matter() == Role.Matter.OPEN;
                if (compound.palisade() && (x + z) % 2 == 0 && free) {
                    grid.set(x, ENCLOSURE + 1, z, Role.POST);
                } else if (pier && free) {
                    grid.set(x, ENCLOSURE + 1, z, Role.LANTERN);
                }
            }
        }
        int z = compound.front();
        for (int x : new int[] {gate.first() - 1, gate.last() + 1}) {
            for (int y = 1; y <= ENCLOSURE + 1; y++) {
                grid.set(x, y, z, Role.DRESSED);
            }
            grid.set(x, ENCLOSURE + 2, z, Role.LANTERN);
        }
        for (int x = gate.first(); x <= gate.last(); x++) {
            grid.set(x, 0, z, Role.PAVING);
            grid.set(x, 1, z, Role.GATE, Facing.NORTH);
            grid.set(x, 2, z, Role.CLEAR);
            grid.set(x, ENCLOSURE, z, compound.palisade() ? Role.BEAM : Role.DRESSED);
            grid.set(x, ENCLOSURE + 1, z, compound.palisade() ? Role.CLEAR : Role.PARAPET);
        }
    }

    /**
     * The store: a lean-to against the west wall, raised a course to carry it, its roof stepping down
     * to two posts; barrels against the wall under it, and hay stacked at its far end.
     */
    private static void shed(Grid grid, Compound compound) {
        if (compound.shed() == 0) {
            return;
        }
        int first = compound.shedNorth();
        int last = first + compound.shed() - 1;
        int wallX = compound.west();
        int high = ENCLOSURE + 1;
        for (int z = first - 1; z <= last + 1; z++) {
            for (int y = 1; y <= high; y++) {
                if (y <= ENCLOSURE || grid.role(wallX, y, z).matter() == Role.Matter.OPEN) {
                    grid.set(wallX, y, z, compound.palisade() ? Role.POST : y == high ? Role.DRESSED : Role.WALL);
                }
            }
        }
        for (int z = first; z <= last; z++) {
            for (int y = 1; y < high; y++) {
                grid.set(wallX + 1, y, z, Role.CLEAR);
            }
            grid.set(wallX + 1, high, z, Role.AWNING, Facing.WEST);
            boolean post = z == first || z == last;
            for (int y = 1; y < high - 1; y++) {
                grid.set(wallX + 2, y, z, post ? Role.POST : Role.CLEAR);
            }
            grid.set(wallX + 2, high - 1, z, Role.AWNING, Facing.WEST);
            if (z == last) {
                grid.set(wallX + 1, 1, z, Role.HAY);
                grid.set(wallX + 1, 2, z, Role.HAY);
            } else {
                grid.set(wallX + 1, 1, z, Role.CRATE);
            }
        }
    }

    /**
     * The lookout: a shaft of masonry with dressed corners, a ring of corbels under its platform,
     * timber posts at the platform's corners with merlons between them, and a pyramid roof whose
     * eaves overhang the corbels (a flat palette leaves it open behind battlements). Stone steps
     * climb to it along the wall, where the yard has the room.
     */
    private static void tower(Grid grid, Compound compound) {
        int p = compound.platform();
        int west = compound.towerWest();
        int north = compound.towerNorth();
        var arrival = compound.arrival();
        var steps = compound.steps();
        for (int z = north; z < north + TOWER; z++) {
            for (int x = west; x < west + TOWER; x++) {
                boolean corner = (x == west || x == west + TOWER - 1) && (z == north || z == north + TOWER - 1);
                boolean middle = x == compound.towerMidX() && z == compound.towerMidZ();
                for (int y = 1; y <= p; y++) {
                    grid.set(x, y, z, corner ? Role.DRESSED : Role.MASONRY);
                }
                boolean open = middle || arrival.filter(new Cell(x, z)::equals).isPresent();
                if (compound.flat()) {
                    grid.set(x, p + 1, z, corner ? Role.DRESSED : open ? Role.CLEAR : Role.PARAPET);
                    grid.set(x, p + 2, z, corner ? Role.PARAPET : Role.CLEAR);
                    continue;
                }
                grid.set(x, p + 1, z, corner ? Role.POST : open ? Role.CLEAR : Role.PARAPET);
                grid.set(x, p + 2, z, corner ? Role.POST : Role.CLEAR);
                grid.set(x, p + 3, z, middle ? Role.CLEAR : Role.BEAM);
                if (middle) {
                    grid.set(x, p + 4, z, Role.BEAM);
                    grid.set(x, p + 5, z, Role.RIDGE);
                } else {
                    grid.set(x, p + 4, z, Role.ROOF, inward(x, z, compound.towerMidX(), compound.towerMidZ()));
                }
            }
        }
        // The corbels, and the roof's eaves over them, one cell out all round.
        Cell top = steps.isEmpty() ? null : steps.getLast();
        for (int z = north - 1; z <= north + TOWER; z++) {
            for (int x = west - 1; x <= west + TOWER; x++) {
                boolean ring = x == west - 1 || x == west + TOWER || z == north - 1 || z == north + TOWER;
                boolean cornerOfRing = (x == west - 1 || x == west + TOWER) && (z == north - 1 || z == north + TOWER);
                if (!ring || !grid.holds(x, p, z)) {
                    continue;
                }
                var into = inward(x, z, compound.towerMidX(), compound.towerMidZ());
                if (!cornerOfRing && !new Cell(x, z).equals(top)) {
                    grid.set(x, p, z, Role.CORBEL, into);
                }
                if (!compound.flat()) {
                    grid.set(x, p + 3, z, Role.ROOF, into);
                }
            }
        }
        // The steps: each a stone stair on a block of masonry, rising towards the platform.
        for (int k = 0; k < steps.size(); k++) {
            var cell = steps.get(k);
            for (int y = 1; y <= k; y++) {
                grid.set(cell.x(), y, cell.z(), Role.MASONRY);
            }
            grid.set(cell.x(), k + 1, cell.z(), Role.MASONRY_STAIR, compound.climbing());
        }
    }

    /** The way from a cell of a ring towards its middle: along x where it is off the middle's column. */
    private static Facing inward(int x, int z, int midX, int midZ) {
        if (x != midX) {
            return x < midX ? Facing.EAST : Facing.WEST;
        }
        return z < midZ ? Facing.SOUTH : Facing.NORTH;
    }

    /**
     * The muster point: the open cell of the yard nearest its middle, marked by a lamp post beside it
     * where the yard keeps its ways open with one. Empty if the yard cannot be crossed from the gate.
     */
    private static Optional<Cell> muster(Grid grid, Compound compound, Cell gateIn, List<Cell> targets) {
        if (!reaches(grid, compound, gateIn, targets)) {
            return Optional.empty();
        }
        var open = new ArrayList<Cell>();
        for (int z = compound.walkFront() + 1; z < compound.front(); z++) {
            for (int x = compound.west() + 1; x < compound.east(); x++) {
                if (passable(grid, x, z) && !compound.inShed(x, z)) {
                    open.add(new Cell(x, z));
                }
            }
        }
        if (open.isEmpty()) {
            return Optional.of(gateIn);
        }
        double cx = open.stream().mapToInt(Cell::x).average().orElse(0);
        double cz = open.stream().mapToInt(Cell::z).average().orElse(0);
        Cell best = null;
        double nearest = Double.MAX_VALUE;
        for (var cell : open) {
            double distance = Math.abs(cell.x() - cx) + Math.abs(cell.z() - cz);
            if (distance < nearest - 1e-9) {
                best = cell;
                nearest = distance;
            }
        }
        var muster = best;
        var withMuster = new ArrayList<>(targets);
        withMuster.add(muster);
        for (var side : new Facing[] {Facing.NORTH, Facing.EAST, Facing.WEST, Facing.SOUTH}) {
            var lamp = muster.towards(side);
            if (!open.contains(lamp) || lamp.equals(gateIn) || targets.contains(lamp)) {
                continue;
            }
            int[] levels = {1, 2, 3};
            for (int y : levels) {
                grid.set(lamp.x(), y, lamp.z(), Role.POST);
            }
            grid.set(lamp.x(), 4, lamp.z(), Role.LANTERN);
            if (reaches(grid, compound, gateIn, withMuster)) {
                break;
            }
            for (int y : levels) {
                grid.set(lamp.x(), y, lamp.z(), Role.OUTSIDE);
            }
            grid.set(lamp.x(), 4, lamp.z(), Role.OUTSIDE);
        }
        return Optional.of(muster);
    }

    /**
     * Dummies for drill, a post with a bale of hay for a head, in a row two cells from the muster
     * point, kept only where every way across the yard stays open.
     */
    private static void drill(Grid grid, Compound compound, Cell gateIn, List<Cell> targets, Cell muster, SimRandom random) {
        // A wide yard drills more at once.
        int wanted = 1 + random.nextInt(MAX_DUMMIES) + (compound.width() >= 19 ? 2 : 0);
        int row = muster.z() + 2 < compound.front() - 1 ? muster.z() + 2 : muster.z() - 2;
        if (row <= compound.walkFront() + 1) {
            return;
        }
        int placed = 0;
        for (int x = compound.west() + 2; x < compound.east() - 1 && placed < wanted; x += 2) {
            var cell = new Cell(x, row);
            boolean near = cell.distanceTo(muster) < 2 || cell.distanceTo(gateIn) < 2 || compound.inShed(x, row)
                    || compound.inShed(x - 1, row) || targets.stream().anyMatch(target -> target.distanceTo(cell) < 2);
            if (near || !passable(grid, x, row)) {
                continue;
            }
            grid.set(x, 1, row, Role.POST);
            grid.set(x, 2, row, Role.HAY);
            if (reaches(grid, compound, gateIn, targets)) {
                placed++;
            } else {
                grid.set(x, 1, row, Role.OUTSIDE);
                grid.set(x, 2, row, Role.OUTSIDE);
            }
        }
    }

    /** Whether one walks on the yard's level from the gate to every target. */
    private static boolean reaches(Grid grid, Compound compound, Cell from, List<Cell> targets) {
        var reached = new boolean[compound.width() * compound.depth()];
        var queue = new ArrayDeque<Cell>();
        reached[from.z() * compound.width() + from.x()] = true;
        queue.add(from);
        while (!queue.isEmpty()) {
            var cell = queue.poll();
            for (var side : Facing.values()) {
                var next = cell.towards(side);
                if (compound.inYard(next.x(), next.z()) && passable(grid, next.x(), next.z())
                        && !reached[next.z() * compound.width() + next.x()]) {
                    reached[next.z() * compound.width() + next.x()] = true;
                    queue.add(next);
                }
            }
        }
        return targets.stream().allMatch(target -> reached[target.z() * compound.width() + target.x()]);
    }

    private static boolean passable(Grid grid, int x, int z) {
        return grid.role(x, 1, z).matter() == Role.Matter.OPEN && grid.role(x, 2, z).matter() == Role.Matter.OPEN;
    }

    private static boolean onTheBeat(int cell, int cells) {
        return Math.min(cell, cells + 1 - cell) % 2 == 0;
    }

    private static Facing mirrored(Facing facing, boolean alongX) {
        if (alongX) {
            return facing == Facing.EAST ? Facing.WEST : facing == Facing.WEST ? Facing.EAST : facing;
        }
        return facing == Facing.NORTH ? Facing.SOUTH : facing == Facing.SOUTH ? Facing.NORTH : facing;
    }

    /** The same compound seen in a mirror across x: west and east trade places, facings and all. */
    private static Grid mirrorX(Grid grid) {
        var mirrored = new Grid(grid.width(), grid.height(), grid.depth());
        for (int y = 0; y < grid.height(); y++) {
            for (int z = 0; z < grid.depth(); z++) {
                for (int x = 0; x < grid.width(); x++) {
                    mirrored.set(grid.width() - 1 - x, y, z, grid.role(x, y, z), mirrored(grid.facing(x, y, z), true));
                }
            }
        }
        return mirrored;
    }

    private static Grid mirrorZ(Grid grid) {
        var mirrored = new Grid(grid.width(), grid.height(), grid.depth());
        for (int y = 0; y < grid.height(); y++) {
            for (int z = 0; z < grid.depth(); z++) {
                for (int x = 0; x < grid.width(); x++) {
                    mirrored.set(x, y, grid.depth() - 1 - z, grid.role(x, y, z), mirrored(grid.facing(x, y, z), false));
                }
            }
        }
        return mirrored;
    }

    private static Anchor mirrorX(Anchor anchor, int width) {
        return new Anchor(anchor.kind(), width - 1 - anchor.x(), anchor.y(), anchor.z(), mirrored(anchor.facing(), true));
    }

    private static Anchor mirrorZ(Anchor anchor, int depth) {
        return new Anchor(anchor.kind(), anchor.x(), anchor.y(), depth - 1 - anchor.z(), mirrored(anchor.facing(), false));
    }
}
