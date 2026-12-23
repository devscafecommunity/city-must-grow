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
 * A house: a box of walls on a stone footing with a post at each corner, a base course of stone
 * under them and a plate of the frame's wood over them, windows at an even beat along its walls, a
 * gable roof with its ridge along the longer side that overhangs every wall by one (eaves at the
 * sides, a verge at the gable ends; a flat roof in a palette that builds flat), a chimney in a side wall that stands over the ridge, bushes at the foot of the walls in
 * the overhang's shelter, a door, as many beds as it is asked for, the lights its rooms need and
 * what furnishes them ({@link Furnishing}). It may have a second floor, reached by a flight of stairs along a
 * wall; its beds then go upstairs first.
 *
 * <p>Its bottom layer takes the place of the land's top block, as a lot has it: the floor is level
 * with the land, and the door opens straight onto it.
 *
 * <p>It is decided in the generator's steps, each from its own random stream, and given up at the
 * first step that cannot be done: the box and roof ({@link Phase#MASSING}), the door
 * ({@link Phase#FACADE}), the stairs ({@link Phase#STAIRS}), the beds and the lights
 * ({@link Phase#INTERIOR}); then the cells are written and checked ({@link VoxelValidator},
 * {@link Phase#VOXEL}). Because the streams are apart, a recipe given a floor more or a bed more
 * keeps its box, its door and its first bed where they were: a house grown, not another house.
 *
 * <p>The house is drawn with its ridge running north to south and flipped on its diagonal if the
 * ridge is to run east to west, so there is one drawing to get right.
 */
public final class HouseGenerator implements StructureGenerator {

    public static final String TYPE = "house";
    public static final int VERSION = 7;
    /** Walls included: a room of three by three. */
    public static final int MIN_SIZE = 5;
    public static final int MAX_SIZE = 15;
    public static final int MAX_FLOORS = 2;
    public static final int MAX_BEDS = 6;

    /**
     * The least a side of a house under a sloped roof is: a box of {@link #MIN_SIZE} and a cell of
     * roof past each wall. A roof never ends flush with a wall (it reads as a box with a lid): it
     * overhangs the side walls by one (eaves) and the gable ends by one (verge), whatever the size.
     * Only a palette that builds flat goes down to {@link #MIN_SIZE}.
     */
    public static final int MIN_SLOPED = MIN_SIZE + 2;
    static final int MIN_WALL = 3;
    static final int MAX_WALL = 4;
    /** The walls of the upper floor: lower under a wide roof, which already gives it height. */
    static final int UPPER_WALL = 3;
    static final int LOW_UPPER_WALL = 2;
    static final int LOW_UPPER_FROM = 9;
    /** A torch's light reaches this far before it is too dim to keep the night's creatures from appearing. */
    static final int LIT = 12;
    private static final int MAX_LIGHTS = 6;
    /** The level of the windows above a floor. */
    private static final int SILL = 2;
    /** From this span on a house of one floor stands on walls of {@link #MAX_WALL}: its roof would crush lower ones. */
    static final int TALL_FROM = 11;
    /** How deep a porch is, from the gable wall with the door to its posts. */
    static final int PORCH = 2;
    /** From this length on a house may give the end with its door to a porch under the roof. */
    static final int PORCH_FROM = 10;
    /** The room left behind a porch keeps at least this much floor for each bed. */
    static final int PORCH_ROOM_PER_BED = 12;
    /** One outside cell in this many, along the foot of the walls, grows a bush. */
    private static final int BUSH_IN = 3;

    /**
     * The box under the roof, the ridge along z: {@code eaves} columns of roof alone on each side
     * and {@code verge} rows of it beyond each gable end, walls of {@code wall} on the ground and, if
     * there is a second floor, of {@code upper} above it. A {@code flat} box has no slopes: its roof
     * lies level on its walls. A {@code porch} of that many rows stands before one gable end ({@code
     * porchNorth} or the south one), under a roof of its own leaning on the wall, below the verge.
     */
    private record Massing(int width, int depth, int eaves, int verge, int wall, int upper, boolean flat, int porch,
                           boolean porchNorth) {

        int boxNorth() {
            return porch > 0 && porchNorth ? porch : verge;
        }

        int boxSouth() {
            return depth - 1 - (porch > 0 && !porchNorth ? porch : verge);
        }

        Massing with(int eaves, int verge, int porch) {
            return new Massing(width, depth, eaves, verge, wall, upper, flat, porch, porchNorth);
        }

        /** Whether the row lies under the house's own roof: the box and its verges. */
        boolean underRoof(int z) {
            return z >= boxNorth() - verge && z <= boxSouth() + verge;
        }

        /** The row of the porch's posts, the farthest from the wall with the door. */
        int porchFront() {
            return porchNorth ? 0 : depth - 1;
        }

        /** The level of the porch roof's high edge, on the wall: under the verge, or at the upper floor. */
        int porchRoof() {
            return storeyed() ? deck() : top();
        }

        boolean inPorch(int x, int z) {
            if (porch == 0 || x < boxWest() || x > boxEast()) {
                return false;
            }
            return porchNorth ? z < boxNorth() : z > boxSouth();
        }

        /** Whether the walls end in a plate of the frame's wood: not where the top row is the windows'. */
        boolean plated() {
            return (storeyed() ? deck() + SILL : SILL) != top();
        }

        int boxWest() {
            return eaves;
        }

        int boxEast() {
            return width - 1 - eaves;
        }

        boolean inBox(int x, int z) {
            return x >= boxWest() && x <= boxEast() && z >= boxNorth() && z <= boxSouth();
        }

        boolean isWall(int x, int z) {
            return inBox(x, z) && (x == boxWest() || x == boxEast() || z == boxNorth() || z == boxSouth());
        }

        boolean isCorner(int x, int z) {
            return (x == boxWest() || x == boxEast()) && (z == boxNorth() || z == boxSouth());
        }

        boolean isRoom(int x, int z) {
            return inBox(x, z) && !isWall(x, z);
        }

        boolean isRoom(Cell cell) {
            return isRoom(cell.x(), cell.z());
        }

        boolean storeyed() {
            return upper > 0;
        }

        /** The level of the upper floor's boards. */
        int deck() {
            return wall + 1;
        }

        /** The level of the top of the walls. */
        int top() {
            return storeyed() ? deck() + upper : wall;
        }

        /** Whether the column is the ridge itself (an odd width has one; an even one has two steps meeting). */
        boolean isRidge(int x) {
            return flat || (width % 2 == 1 && x == width / 2);
        }

        /** The level of the roof over column {@code x}: it steps up by one towards the ridge. */
        int roofY(int x) {
            if (flat) {
                return top() + 1;
            }
            int in = Math.min(x, width - 1 - x);
            return top() + in - eaves + (isRidge(x) ? 0 : 1);
        }

        int height() {
            return roofY((width - 1) / 2) + 1;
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

    /** The stairs: from {@code approach} on the ground, a step up at each cell of {@code steps}, the last at the deck. */
    private record Flight(Cell approach, List<Cell> steps, Facing up) {

        Cell top() {
            return steps.getLast();
        }
    }

    /**
     * One floor's room as it is furnished: where nothing can be walked ({@code shut}: the stairs
     * on the ground, their well upstairs), where nothing may stand in the way ({@code kept}: the
     * cell inside the door, the foot and the head of the stairs), its beds and its light.
     */
    private static final class Storey {

        private final Massing massing;
        /** The level one stands at. */
        private final int y;
        private final Cell from;
        private final List<Cell> shut;
        private final List<Cell> kept;
        private final List<Bed> beds = new ArrayList<>();
        private final List<Cell> lights = new ArrayList<>();

        Storey(Massing massing, int y, Cell from, List<Cell> shut, List<Cell> kept) {
            this.massing = massing;
            this.y = y;
            this.from = from;
            this.shut = shut;
            this.kept = kept;
        }

        private boolean bedOn(Cell cell) {
            return beds.stream().anyMatch(bed -> bed.on(cell));
        }

        /** Whether furniture may go on the cell. */
        private boolean free(Cell cell) {
            return massing.isRoom(cell) && !shut.contains(cell) && !kept.contains(cell) && !cell.equals(from) && !bedOn(cell)
                    && !lights.contains(cell);
        }

        /** How far the cell is from the nearest light. */
        private int dark(Cell cell) {
            return lights.stream().mapToInt(cell::distanceTo).min().orElse(Integer.MAX_VALUE);
        }

        /** The cells one can walk to from where one comes in, the beds standing where they are. */
        private boolean[] reached() {
            var reached = new boolean[massing.width() * massing.depth()];
            var queue = new ArrayDeque<Cell>();
            reached[from.z() * massing.width() + from.x()] = true;
            queue.add(from);
            while (!queue.isEmpty()) {
                var cell = queue.poll();
                for (var side : Facing.values()) {
                    var next = cell.towards(side);
                    if (massing.isRoom(next) && !shut.contains(next) && !bedOn(next)
                            && !reached[next.z() * massing.width() + next.x()]) {
                        reached[next.z() * massing.width() + next.x()] = true;
                        queue.add(next);
                    }
                }
            }
            return reached;
        }

        /** Whether one can still walk to every cell kept free, and to a cell beside every bed. */
        private boolean bedsReached() {
            var reached = reached();
            for (var cell : kept) {
                if (!reached[cell.z() * massing.width() + cell.x()]) {
                    return false;
                }
            }
            for (var bed : beds) {
                boolean beside = false;
                for (var cell : List.of(bed.foot(), bed.head())) {
                    for (var side : Facing.values()) {
                        var next = cell.towards(side);
                        beside |= massing.isRoom(next) && reached[next.z() * massing.width() + next.x()];
                    }
                }
                if (!beside) {
                    return false;
                }
            }
            return true;
        }

        /**
         * Puts one more bed: its head against a wall, with a cell beside it to get up into, no bed
         * cut off by it; as far from the way in as the room allows, in a corner if it can. False
         * if the room takes no more.
         */
        boolean addBed(SimRandom random) {
            var best = new ArrayList<Bed>();
            int bestScore = Integer.MIN_VALUE;
            for (int z = massing.boxNorth() + 1; z < massing.boxSouth(); z++) {
                for (int x = massing.boxWest() + 1; x < massing.boxEast(); x++) {
                    for (var facing : Facing.values()) {
                        var bed = new Bed(new Cell(x, z), facing);
                        var head = bed.head();
                        if (!free(bed.foot()) || !free(head) || massing.isRoom(head.towards(facing))) {
                            continue;
                        }
                        beds.add(bed);
                        boolean sound = bedsReached();
                        beds.removeLast();
                        if (!sound) {
                            continue;
                        }
                        boolean cornered = !massing.isRoom(head.towards(facing.rotated(1)))
                                || !massing.isRoom(head.towards(facing.rotated(3)));
                        int score = 2 * head.distanceTo(from) + (cornered ? 1 : 0);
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

        /**
         * The first light stands in the room's free corner farthest from the first bed's head (from
         * the way in, in a room without beds); in a room with no corner left, in its farthest free
         * cell. Then one more wherever the room is still too far from any ({@link #LIT}), so that
         * nothing the night brings finds a dark corner indoors. False if the room takes no light.
         */
        boolean addLights() {
            var away = beds.isEmpty() ? from : beds.getFirst().head();
            Cell best = null;
            for (int z : new int[] {massing.boxNorth() + 1, massing.boxSouth() - 1}) {
                for (int x : new int[] {massing.boxWest() + 1, massing.boxEast() - 1}) {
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

        /** The cell of the room, of all of it or only of what is free, for which {@code distance} is greatest. */
        private Cell farthest(ToIntFunction<Cell> distance, boolean freeOnly) {
            Cell best = null;
            for (int z = massing.boxNorth() + 1; z < massing.boxSouth(); z++) {
                for (int x = massing.boxWest() + 1; x < massing.boxEast(); x++) {
                    var cell = new Cell(x, z);
                    // Darkness counts every cell of the room: under the high end of the stairs one stands too.
                    if ((freeOnly ? free(cell) : massing.isRoom(cell))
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

    /** Under a sloped roof a house is {@link #MIN_SLOPED} at least; where the palette builds flat, {@link #MIN_SIZE}. */
    @Override
    public int minSize(String palette) {
        return Palettes.find(palette).filter(Palette::flatRoofed).isPresent() ? MIN_SIZE : MIN_SLOPED;
    }

    @Override
    public Outcome generate(StructureRecipe recipe) {
        var shell = shell(recipe);
        return shell instanceof Outcome.Built built
                ? new Outcome.Built(Furnishing.furnish(built.plan(), Furnishing.Use.HOUSE, Phase.FURNISHING.random(recipe.seed())))
                : shell;
    }

    /**
     * The house before its rooms are furnished: walls, roof, door, stairs, beds and lights. What a
     * structure made of a house (a tavern) starts from, to furnish it its own way.
     */
    Outcome shell(StructureRecipe recipe) {
        if (!recipe.type().equals(TYPE) || recipe.version() != VERSION) {
            return new Outcome.Inviable(Phase.PROGRAM, "not a house of version " + VERSION);
        }
        var palette = Palettes.find(recipe.palette());
        if (palette.isEmpty()) {
            return new Outcome.Inviable(Phase.PROGRAM, "no palette " + recipe.palette());
        }
        boolean flat = palette.get().flatRoofed();
        if (recipe.floors() > MAX_FLOORS || recipe.beds() < 1 || recipe.beds() > MAX_BEDS) {
            return new Outcome.Inviable(Phase.PROGRAM, "a house has up to " + MAX_FLOORS + " floors and 1 to " + MAX_BEDS
                    + " beds");
        }
        if (Math.min(recipe.width(), recipe.depth()) < MIN_SIZE || Math.max(recipe.width(), recipe.depth()) > MAX_SIZE) {
            return new Outcome.Inviable(Phase.MASSING, "a house is " + MIN_SIZE + " to " + MAX_SIZE + " a side");
        }
        if (!flat && Math.min(recipe.width(), recipe.depth()) < MIN_SLOPED) {
            return new Outcome.Inviable(Phase.MASSING, "a sloped roof overhangs every wall: " + MIN_SLOPED + " a side at least");
        }
        var mass = Phase.MASSING.random(recipe.seed());
        // The ridge runs along the longer side; a square house takes either.
        boolean flipped = recipe.width() > recipe.depth() || (recipe.width() == recipe.depth() && mass.nextInt(2) == 1);
        int span = flipped ? recipe.depth() : recipe.width();
        int length = flipped ? recipe.width() : recipe.depth();
        // A flat roof has no eaves; the draw is made all the same, so the walls' height stays the seed's.
        // Every sloped roof overhangs its walls by one, at the sides and at the gable ends.
        int eaves = flat ? 0 : 1;
        int verge = flat ? 0 : 1;
        int wall = MIN_WALL + mass.nextInt(MAX_WALL - MIN_WALL + 1);
        int upper = recipe.floors() < 2 ? 0 : span >= LOW_UPPER_FROM && !flat ? LOW_UPPER_WALL : UPPER_WALL;
        // A porch only where the room it is taken from stays roomy for its beds.
        int roomLeft = (span - 2 * eaves - 2) * (length - verge - PORCH - 2);
        boolean roomy = roomLeft >= PORCH_ROOM_PER_BED * recipe.beds();
        // Drawn whether or not a porch can be had, so what follows draws the same.
        boolean wantsPorch = mass.nextInt(3) != 0;
        boolean porchNorth = mass.nextInt(2) == 0;
        boolean porch = wantsPorch && length >= PORCH_FROM && !flat && roomy;
        if (upper == 0 && (porch || span >= TALL_FROM)) {
            // A wide roof over low walls squats; a porch's roof needs the height to walk under its edge.
            wall = MAX_WALL;
        }
        var full = new Massing(span, length, eaves, verge, wall, upper, flat, porch ? PORCH : 0, porchNorth);
        var built = build(recipe, full, flipped);
        // A porch the room cannot spare: the same house without it.
        return built instanceof Outcome.Inviable && porch ? build(recipe, full.with(eaves, verge, 0), flipped) : built;
    }

    private static Outcome build(StructureRecipe recipe, Massing massing, boolean flipped) {
        var facade = Phase.FACADE.random(recipe.seed());
        var drawn = Facing.values()[facade.nextInt(4)];
        // The door opens under the porch, where there is one.
        var front = massing.porch() == 0 ? drawn : massing.porchNorth() ? Facing.NORTH : Facing.SOUTH;
        var door = door(massing, front, facade);
        var inside = door.towards(front.rotated(2));

        Optional<Flight> flight = Optional.empty();
        if (massing.storeyed()) {
            flight = flight(massing, inside, Phase.STAIRS.random(recipe.seed()));
            if (flight.isEmpty()) {
                return new Outcome.Inviable(Phase.STAIRS, "no room for the stairs");
            }
        }
        var storeys = new ArrayList<Storey>();
        storeys.add(new Storey(massing, 1, inside, flight.map(Flight::steps).orElse(List.of()),
                flight.map(found -> List.of(found.approach())).orElse(List.of())));
        flight.ifPresent(found -> storeys.add(upstairs(massing, found)));

        // Beds go upstairs first, where there is an upstairs; what does not fit there sleeps below.
        var interior = Phase.INTERIOR.random(recipe.seed());
        int placed = 0;
        for (var storey : storeys.reversed()) {
            while (placed < recipe.beds() && storey.addBed(interior)) {
                placed++;
            }
        }
        if (placed < recipe.beds()) {
            return new Outcome.Inviable(Phase.INTERIOR, "no place for " + recipe.beds() + " beds");
        }
        if (!storeys.getFirst().addLights()) {
            return new Outcome.Inviable(Phase.INTERIOR, "no room left to stand in");
        }
        storeys.stream().skip(1).forEach(Storey::addLights);

        var grid = voxelise(massing, front, door, flight, storeys, Phase.TRIM.random(recipe.seed()));
        var anchors = new ArrayList<Anchor>();
        anchors.add(new Anchor(Anchor.Kind.ENTRANCE, door.x(), 1, door.z(), front));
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
        var plan = flipped
                ? new StructurePlan(recipe, grid.transposed(), Grid.transposed(front),
                        anchors.stream().map(Anchor::transposed).toList())
                : new StructurePlan(recipe, grid, front, anchors);
        var flaws = VoxelValidator.check(plan, List.of(AgentProfile.VILLAGER, AgentProfile.PLAYER));
        return flaws.isEmpty() ? new Outcome.Built(plan) : new Outcome.Inviable(Phase.VOXEL, flaws.getFirst().toString());
    }

    /** The door's place in the front wall: in its middle, or one aside where the wall is long enough. */
    private static Cell door(Massing massing, Facing front, SimRandom random) {
        boolean gableEnd = front == Facing.NORTH || front == Facing.SOUTH;
        int first = gableEnd ? massing.boxWest() + 1 : massing.boxNorth() + 1;
        int cells = gableEnd ? massing.boxEast() - massing.boxWest() - 1 : massing.boxSouth() - massing.boxNorth() - 1;
        var choices = new TreeSet<Integer>(List.of((cells - 1) / 2, cells / 2));
        if (cells >= 5) {
            choices.add((cells - 1) / 2 - 1);
            choices.add(cells / 2 + 1);
        }
        int along = first + List.copyOf(choices).get(random.nextInt(choices.size()));
        return switch (front) {
            case NORTH -> new Cell(along, massing.boxNorth());
            case SOUTH -> new Cell(along, massing.boxSouth());
            case WEST -> new Cell(massing.boxWest(), along);
            case EAST -> new Cell(massing.boxEast(), along);
        };
    }

    /**
     * The stairs: a straight flight along one of the walls, a step for each level up to the deck,
     * with a cell of the room before its first step, clear of the cell inside the door and leaving
     * the way from the door to its foot open. Any of those that fit, by the seed.
     */
    private static Optional<Flight> flight(Massing massing, Cell inside, SimRandom random) {
        var fitting = new ArrayList<Flight>();
        for (var up : Facing.values()) {
            boolean alongZ = up.dx() == 0;
            int[] lines = alongZ ? new int[] {massing.boxWest() + 1, massing.boxEast() - 1}
                    : new int[] {massing.boxNorth() + 1, massing.boxSouth() - 1};
            int first = alongZ ? massing.boxNorth() + 1 : massing.boxWest() + 1;
            int last = alongZ ? massing.boxSouth() - 1 : massing.boxEast() - 1;
            for (int line : lines) {
                for (int start = first; start <= last; start++) {
                    var approach = alongZ ? new Cell(line, start) : new Cell(start, line);
                    var steps = new ArrayList<Cell>();
                    var cell = approach;
                    boolean fits = massing.isRoom(approach);
                    for (int step = 0; step < massing.deck() && fits; step++) {
                        cell = cell.towards(up);
                        fits = massing.isRoom(cell) && !cell.equals(inside);
                        steps.add(cell);
                    }
                    if (fits) {
                        var found = new Flight(approach, List.copyOf(steps), up);
                        var ground = new Storey(massing, 1, inside, found.steps(), List.of());
                        if (ground.reached()[approach.z() * massing.width() + approach.x()]) {
                            fitting.add(found);
                        }
                    }
                }
            }
        }
        return fitting.isEmpty() ? Optional.empty() : Optional.of(fitting.get(random.nextInt(fitting.size())));
    }

    /** The upper floor: one comes in at the head of the stairs; their well is shut, the cells round their head kept. */
    private static Storey upstairs(Massing massing, Flight flight) {
        var top = flight.top();
        var well = flight.steps().subList(0, flight.steps().size() - 1);
        var landing = new ArrayList<Cell>();
        for (var side : Facing.values()) {
            var beside = top.towards(side);
            if (massing.isRoom(beside) && !well.contains(beside)) {
                landing.add(beside);
            }
        }
        return new Storey(massing, massing.deck() + 1, top, well, landing);
    }

    private static Grid voxelise(Massing massing, Facing front, Cell door, Optional<Flight> flight, List<Storey> storeys,
                                 SimRandom trim) {
        var chimney = chimney(massing, door, trim);
        // The chimney stands one over the ridge.
        var grid = new Grid(massing.width(), massing.height() + (chimney.isPresent() ? 1 : 0), massing.depth());
        for (int z = 0; z < massing.depth(); z++) {
            for (int x = 0; x < massing.width(); x++) {
                int roof = massing.roofY(x);
                boolean wall = massing.isWall(x, z);
                boolean deck = massing.storeyed() && massing.inBox(x, z);
                // Under the eaves the land stays; in the box its top block gives way to the footing and the floor.
                grid.set(x, 0, z, massing.inPorch(x, z) ? Role.DECK
                        : !massing.inBox(x, z) ? Role.GROUND : wall ? Role.PLINTH : Role.FLOOR);
                if (!massing.underRoof(z)) {
                    continue;
                }
                for (int y = 1; y < roof; y++) {
                    Role role;
                    if (wall && y <= massing.top()) {
                        role = massing.isCorner(x, z) ? Role.POST
                                : deck && y == massing.deck() ? Role.BEAM
                                : y == 1 ? Role.BASE
                                : y == massing.top() && massing.plated() ? Role.BEAM
                                : Role.WALL;
                    } else if (wall) {
                        // Above the walls only the ends of the ridge are shut, up to the roof.
                        role = Role.GABLE;
                    } else {
                        role = deck && y == massing.deck() ? Role.FLOOR : Role.CLEAR;
                    }
                    grid.set(x, y, z, role);
                }
                if (massing.isRidge(x)) {
                    grid.set(x, roof, z, Role.RIDGE);
                } else {
                    grid.set(x, roof, z, Role.ROOF, x < massing.width() / 2 ? Facing.EAST : Facing.WEST);
                }
            }
        }
        windows(grid, massing, SILL);
        if (massing.storeyed()) {
            windows(grid, massing, massing.deck() + SILL);
        }
        chimney.ifPresent(stack -> {
            for (int y = 1; y < grid.height(); y++) {
                grid.set(stack.x(), y, stack.z(), Role.CHIMNEY);
            }
        });
        bushes(grid, massing, door, trim);
        flight.ifPresent(found -> {
            for (int step = 0; step < found.steps().size(); step++) {
                var cell = found.steps().get(step);
                // The well: the boards give way over every step but the last, which is one of them.
                grid.set(cell.x(), massing.deck(), cell.z(), Role.CLEAR);
                grid.set(cell.x(), step + 1, cell.z(), Role.STEP, found.up());
                if (step == 1) {
                    // Under the second step there is no room to stand: it rests on a block of the floor's boards.
                    grid.set(cell.x(), 1, cell.z(), Role.FLOOR);
                }
            }
        });
        var wayIn = front.rotated(2);
        grid.set(door.x(), 1, door.z(), Role.DOOR_LOWER, wayIn);
        grid.set(door.x(), 2, door.z(), Role.DOOR_UPPER, wayIn);
        porch(grid, massing, door);
        // Shutters on the ground floor only: up the wall they would crowd the gable and the ledge.
        shutters(grid, SILL);
        attic(grid, massing);
        if (massing.storeyed()) {
            ledge(grid, massing);
        }
        for (var storey : storeys) {
            for (var bed : storey.beds) {
                grid.set(bed.foot().x(), storey.y, bed.foot().z(), Role.BED_FOOT, bed.facing());
                grid.set(bed.head().x(), storey.y, bed.head().z(), Role.BED_HEAD, bed.facing());
            }
            for (var light : storey.lights) {
                grid.set(light.x(), storey.y, light.z(), Role.LIGHT);
            }
        }
        return grid;
    }

    /**
     * The porch: boards on the land, a post at each front corner, a rail along its open sides but
     * for the way to the door, and a roof of its own stepping down from the wall to the posts.
     */
    private static void porch(Grid grid, Massing massing, Cell door) {
        if (massing.porch() == 0) {
            return;
        }
        var toHouse = massing.porchNorth() ? Facing.SOUTH : Facing.NORTH;
        int low = massing.porchRoof() - (massing.porch() - 1);
        for (int x = massing.boxWest(); x <= massing.boxEast(); x++) {
            for (int z = 0; z < massing.depth(); z++) {
                if (!massing.inPorch(x, z)) {
                    continue;
                }
                boolean front = z == massing.porchFront();
                boolean side = x == massing.boxWest() || x == massing.boxEast();
                int level = low + Math.abs(z - massing.porchFront());
                for (int y = 1; y < level; y++) {
                    Role role = front && side ? Role.POST
                            : y == 1 && side ? Role.RAIL
                            : y == 1 && front && Math.abs(x - door.x()) > 1 ? Role.RAIL
                            : Role.CLEAR;
                    grid.set(x, y, z, role);
                }
                grid.set(x, level, z, Role.AWNING, toHouse);
            }
        }
    }

    /** A window high in each gable that stands tall enough, over the middle of the wall. */
    private static void attic(Grid grid, Massing massing) {
        if (massing.flat()) {
            return;
        }
        int y = massing.top() + 2;
        for (int x : new int[] {(massing.width() - 1) / 2, massing.width() / 2}) {
            if (massing.roofY(x) - massing.top() < 4) {
                continue;
            }
            grid.set(x, y, massing.boxNorth(), Role.WINDOW, Facing.NORTH);
            grid.set(x, y, massing.boxSouth(), Role.WINDOW, Facing.SOUTH);
        }
    }

    /**
     * Shutters folded back beside each window of level {@code y} in the long walls, under the eaves:
     * the gable ends keep their windows bare, the porch and the verge are dressing enough there.
     */
    private static void shutters(Grid grid, int y) {
        var found = new ArrayList<int[]>();
        {
            for (int z = 0; z < grid.depth(); z++) {
                for (int x = 0; x < grid.width(); x++) {
                    if (grid.role(x, y, z) == Role.WINDOW) {
                        found.add(new int[] {x, y, z});
                    }
                }
            }
        }
        for (var window : found) {
            var out = grid.facing(window[0], window[1], window[2]);
            if (out.dx() == 0) {
                continue;
            }
            for (var aside : new Facing[] {out.rotated(1), out.rotated(3)}) {
                int x = window[0] + out.dx() + aside.dx();
                int z = window[2] + out.dz() + aside.dz();
                var beside = grid.role(window[0] + aside.dx(), window[1], window[2] + aside.dz());
                boolean plain = beside == Role.WALL || beside == Role.POST || beside == Role.GABLE;
                if (plain && grid.holds(x, window[1], z) && grid.role(x, window[1], z) == Role.CLEAR) {
                    grid.set(x, window[1], z, Role.SHUTTER, out);
                }
            }
        }
    }

    /** A ledge round the walls at the upper floor's level, in the air the overhang keeps. */
    private static void ledge(Grid grid, Massing massing) {
        int y = massing.deck();
        for (int z = 0; z < massing.depth(); z++) {
            for (int x = 0; x < massing.width(); x++) {
                boolean ring = !massing.inBox(x, z) && x >= massing.boxWest() - 1 && x <= massing.boxEast() + 1
                        && z >= massing.boxNorth() - 1 && z <= massing.boxSouth() + 1;
                boolean byChimney = false;
                for (var side : Facing.values()) {
                    int nx = x + side.dx();
                    int nz = z + side.dz();
                    byChimney |= grid.holds(nx, y, nz) && grid.role(nx, y, nz) == Role.CHIMNEY;
                }
                if (ring && !byChimney && grid.role(x, y, z) == Role.CLEAR) {
                    grid.set(x, y, z, Role.LEDGE);
                }
            }
        }
    }

    /**
     * Windows at level {@code y} of the four walls, at an even beat counted from both ends of each
     * (one in the middle of a short wall, a pair either side of the middle of a long one). The
     * door, put in afterwards, takes the place of the one it falls on.
     */
    private static void windows(Grid grid, Massing massing, int y) {
        int across = massing.boxEast() - massing.boxWest() - 1;
        for (int cell = 1; cell <= across; cell++) {
            if (onTheBeat(cell, across)) {
                grid.set(massing.boxWest() + cell, y, massing.boxNorth(), Role.WINDOW, Facing.NORTH);
                grid.set(massing.boxWest() + cell, y, massing.boxSouth(), Role.WINDOW, Facing.SOUTH);
            }
        }
        int along = massing.boxSouth() - massing.boxNorth() - 1;
        for (int cell = 1; cell <= along; cell++) {
            if (onTheBeat(cell, along)) {
                grid.set(massing.boxWest(), y, massing.boxNorth() + cell, Role.WINDOW, Facing.WEST);
                grid.set(massing.boxEast(), y, massing.boxNorth() + cell, Role.WINDOW, Facing.EAST);
            }
        }
    }

    /**
     * Where the chimney stands: in one of the side walls (never the one with the door), between
     * two windows, away from the corners where the wall is long enough. None under a flat roof.
     */
    private static Optional<Cell> chimney(Massing massing, Cell door, SimRandom random) {
        if (massing.flat()) {
            return Optional.empty();
        }
        int along = massing.boxSouth() - massing.boxNorth() - 1;
        var places = new ArrayList<Cell>();
        for (int x : new int[] {massing.boxWest(), massing.boxEast()}) {
            for (int cell = 1; cell <= along && door.x() != x; cell++) {
                boolean byCorner = Math.min(cell, along + 1 - cell) == 1;
                if (!onTheBeat(cell, along) && (!byCorner || along < 5)) {
                    places.add(new Cell(x, massing.boxNorth() + cell));
                }
            }
        }
        return places.isEmpty() ? Optional.empty() : Optional.of(places.get(random.nextInt(places.size())));
    }

    /**
     * Bushes at the foot of the walls, where the roof's overhang leaves land beside them: one cell
     * in {@link #BUSH_IN}, never by a corner post (the way round the house stays open) nor by the door.
     */
    private static void bushes(Grid grid, Massing massing, Cell door, SimRandom random) {
        for (int z = 0; z < massing.depth(); z++) {
            for (int x = 0; x < massing.width(); x++) {
                if (massing.inBox(x, z) || massing.inPorch(x, z)) {
                    continue;
                }
                var cell = new Cell(x, z);
                boolean byWall = false;
                for (var side : Facing.values()) {
                    var next = cell.towards(side);
                    byWall |= massing.isWall(next.x(), next.z()) && !massing.isCorner(next.x(), next.z());
                }
                boolean byDoor = Math.abs(x - door.x()) <= 1 && Math.abs(z - door.z()) <= 1;
                if (byWall && !byDoor && random.nextInt(BUSH_IN) == 0) {
                    grid.set(x, 1, z, Role.BUSH);
                }
            }
        }
    }

    private static boolean onTheBeat(int cell, int cells) {
        return Math.min(cell, cells + 1 - cell) % 2 == 0;
    }
}
