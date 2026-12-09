package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.core.building.Facing;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;

/**
 * The smallest house worth the name: a box of walls on a stone footing with a post at each corner,
 * a gable roof with its ridge along the longer side (and eaves, where the box is wide enough), a
 * door, a bed for one and a light. One room: the windows, the rooms and the floors come next.
 *
 * <p>Its bottom layer takes the place of the land's top block, as a lot has it: the floor is level
 * with the land, and the door opens straight onto it.
 *
 * <p>It is decided in the generator's steps, each from its own random stream, and given up at the
 * first step that cannot be done: the box and roof ({@link Phase#MASSING}), the door
 * ({@link Phase#FACADE}), the bed and the light ({@link Phase#INTERIOR}); then the cells are
 * written and checked ({@link VoxelValidator}, {@link Phase#VOXEL}).
 *
 * <p>The house is drawn with its ridge running north to south and flipped on its diagonal if the
 * ridge is to run east to west, so there is one drawing to get right.
 */
public final class HouseGenerator implements StructureGenerator {

    public static final String TYPE = "house";
    public static final int VERSION = 1;
    /** Walls included: a room of three by three. */
    public static final int MIN_SIZE = 5;
    public static final int MAX_SIZE = 15;
    /** From this width on the roof may overhang the side walls by one. */
    static final int EAVES_FROM = 7;
    static final int MIN_WALL = 3;
    static final int MAX_WALL = 4;
    /** A bed, the cell beside it, the cell inside the door, a light: the least a room holds. */
    private static final int ROOM_NEEDED = 5;

    /** The box under the roof, the ridge along z: {@code eaves} columns of roof alone on each side. */
    private record Massing(int width, int depth, int eaves, int wall) {

        int boxWest() {
            return eaves;
        }

        int boxEast() {
            return width - 1 - eaves;
        }

        boolean inBox(int x, int z) {
            return x >= boxWest() && x <= boxEast() && z >= 0 && z < depth;
        }

        boolean isWall(int x, int z) {
            return inBox(x, z) && (x == boxWest() || x == boxEast() || z == 0 || z == depth - 1);
        }

        boolean isCorner(int x, int z) {
            return (x == boxWest() || x == boxEast()) && (z == 0 || z == depth - 1);
        }

        boolean isRoom(int x, int z) {
            return inBox(x, z) && !isWall(x, z);
        }

        int room() {
            return (boxEast() - boxWest() - 1) * (depth - 2);
        }

        /** Whether the column is the ridge itself (an odd width has one; an even one has two steps meeting). */
        boolean isRidge(int x) {
            return width % 2 == 1 && x == width / 2;
        }

        /** The level of the roof over column {@code x}: it steps up by one towards the ridge. */
        int roofY(int x) {
            int in = Math.min(x, width - 1 - x);
            return wall + in - eaves + (isRidge(x) ? 0 : 1);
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
            return new Outcome.Inviable(Phase.PROGRAM, "not a house of version " + VERSION);
        }
        if (Palettes.find(recipe.palette()).isEmpty()) {
            return new Outcome.Inviable(Phase.PROGRAM, "no palette " + recipe.palette());
        }
        if (Math.min(recipe.width(), recipe.depth()) < MIN_SIZE || Math.max(recipe.width(), recipe.depth()) > MAX_SIZE) {
            return new Outcome.Inviable(Phase.MASSING, "a house is " + MIN_SIZE + " to " + MAX_SIZE + " a side");
        }
        var mass = Phase.MASSING.random(recipe.seed());
        // The ridge runs along the longer side; a square house takes either.
        boolean flipped = recipe.width() > recipe.depth() || (recipe.width() == recipe.depth() && mass.nextInt(2) == 1);
        int span = flipped ? recipe.depth() : recipe.width();
        int length = flipped ? recipe.width() : recipe.depth();
        int eaves = span >= EAVES_FROM && mass.nextInt(3) != 0 ? 1 : 0;
        var massing = new Massing(span, length, eaves, MIN_WALL + mass.nextInt(MAX_WALL - MIN_WALL + 1));

        var facade = Phase.FACADE.random(recipe.seed());
        var front = Facing.values()[facade.nextInt(4)];
        var door = door(massing, front, facade);
        var inside = door.towards(front.rotated(2));

        var bed = bed(massing, inside, Phase.INTERIOR.random(recipe.seed()));
        if (bed.isEmpty()) {
            return new Outcome.Inviable(Phase.INTERIOR, "no place for a bed");
        }
        var light = light(massing, inside, bed.get());
        if (light.isEmpty() || massing.room() < ROOM_NEEDED) {
            return new Outcome.Inviable(Phase.INTERIOR, "no room left to stand in");
        }

        var grid = voxelise(massing, front, door, bed.get(), light.get());
        var anchors = List.of(
                new Anchor(Anchor.Kind.ENTRANCE, door.x(), 1, door.z(), front),
                new Anchor(Anchor.Kind.BED, bed.get().foot().x(), 1, bed.get().foot().z(), bed.get().facing()),
                new Anchor(Anchor.Kind.LIGHT, light.get().x(), 1, light.get().z(), Facing.NORTH));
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
        int first = gableEnd ? massing.boxWest() + 1 : 1;
        int cells = gableEnd ? massing.boxEast() - massing.boxWest() - 1 : massing.depth() - 2;
        var choices = new TreeSet<Integer>(List.of((cells - 1) / 2, cells / 2));
        if (cells >= 5) {
            choices.add((cells - 1) / 2 - 1);
            choices.add(cells / 2 + 1);
        }
        int along = first + List.copyOf(choices).get(random.nextInt(choices.size()));
        return switch (front) {
            case NORTH -> new Cell(along, 0);
            case SOUTH -> new Cell(along, massing.depth() - 1);
            case WEST -> new Cell(massing.boxWest(), along);
            case EAST -> new Cell(massing.boxEast(), along);
        };
    }

    /**
     * Where the bed goes: its head against a wall, clear of the cell inside the door, with a cell
     * beside it to get up into; as far from the door as the room allows, in a corner if it can.
     */
    private static Optional<Bed> bed(Massing massing, Cell inside, SimRandom random) {
        var best = new ArrayList<Bed>();
        int bestScore = Integer.MIN_VALUE;
        for (int z = 1; z < massing.depth() - 1; z++) {
            for (int x = massing.boxWest() + 1; x < massing.boxEast(); x++) {
                for (var facing : Facing.values()) {
                    var bed = new Bed(new Cell(x, z), facing);
                    var head = bed.head();
                    var beyond = head.towards(facing);
                    if (!massing.isRoom(head.x(), head.z()) || massing.isRoom(beyond.x(), beyond.z()) || bed.on(inside)
                            || !hasLanding(massing, bed)) {
                        continue;
                    }
                    boolean cornered = !massing.isRoom(head.towards(facing.rotated(1)).x(), head.towards(facing.rotated(1)).z())
                            || !massing.isRoom(head.towards(facing.rotated(3)).x(), head.towards(facing.rotated(3)).z());
                    int score = 2 * head.distanceTo(inside) + (cornered ? 1 : 0);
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
        return best.isEmpty() ? Optional.empty() : Optional.of(best.get(random.nextInt(best.size())));
    }

    /** Whether a cell of the room beside the bed is free to stand in. */
    private static boolean hasLanding(Massing massing, Bed bed) {
        for (var cell : List.of(bed.foot(), bed.head())) {
            for (var side : Facing.values()) {
                var beside = cell.towards(side);
                if (massing.isRoom(beside.x(), beside.z()) && !bed.on(beside)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The light stands in the room's free corner farthest from the bed's head, never in the doorway. */
    private static Optional<Cell> light(Massing massing, Cell inside, Bed bed) {
        Cell best = null;
        for (int z : new int[] {1, massing.depth() - 2}) {
            for (int x : new int[] {massing.boxWest() + 1, massing.boxEast() - 1}) {
                var corner = new Cell(x, z);
                if (!bed.on(corner) && !corner.equals(inside)
                        && (best == null || corner.distanceTo(bed.head()) > best.distanceTo(bed.head()))) {
                    best = corner;
                }
            }
        }
        return Optional.ofNullable(best);
    }

    private static Grid voxelise(Massing massing, Facing front, Cell door, Bed bed, Cell light) {
        var grid = new Grid(massing.width(), massing.height(), massing.depth());
        for (int z = 0; z < massing.depth(); z++) {
            for (int x = 0; x < massing.width(); x++) {
                int roof = massing.roofY(x);
                boolean wall = massing.isWall(x, z);
                // Under the eaves the land stays; in the box its top block gives way to the footing and the floor.
                grid.set(x, 0, z, !massing.inBox(x, z) ? Role.GROUND : wall ? Role.PLINTH : Role.FLOOR);
                for (int y = 1; y < roof; y++) {
                    Role role;
                    if (wall && y <= massing.wall()) {
                        role = massing.isCorner(x, z) ? Role.POST : Role.WALL;
                    } else {
                        // Above the walls only the ends of the ridge are shut, up to the roof.
                        role = wall ? Role.GABLE : Role.CLEAR;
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
        var wayIn = front.rotated(2);
        grid.set(door.x(), 1, door.z(), Role.DOOR_LOWER, wayIn);
        grid.set(door.x(), 2, door.z(), Role.DOOR_UPPER, wayIn);
        grid.set(bed.foot().x(), 1, bed.foot().z(), Role.BED_FOOT, bed.facing());
        grid.set(bed.head().x(), 1, bed.head().z(), Role.BED_HEAD, bed.facing());
        grid.set(light.x(), 1, light.z(), Role.LIGHT);
        return grid;
    }
}
