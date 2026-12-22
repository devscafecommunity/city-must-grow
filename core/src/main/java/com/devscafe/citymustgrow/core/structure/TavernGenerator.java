package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.core.building.Facing;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * The village's tavern (decision tavernas-e-mercenarios §3): a house of the {@link HouseGenerator}
 * of two floors whose ground floor is the taproom and whose upper floor holds the rooms where
 * travellers sleep (its beds). In the taproom, the bar: barrels against the wall farthest from the
 * door, the keeper's place before them ({@link Anchor.Kind#WORK_SPOT}, facing the room) and the
 * counter before the keeper, open at one end; then as many tables as the floor holds, each a slab
 * on the floor with a chair (a stair) on two sides, its back away from the table.
 *
 * <p>Everything is placed one piece at a time where it leaves the house sound (every bed, the
 * stairs and the keeper's place still walked to from the door: {@link VoxelValidator}); a house
 * whose bar finds no place is given up for the next one drawn from the seed. A recipe's
 * {@code floors} is always {@link #FLOORS}; its {@code beds} are the rooms.
 */
public final class TavernGenerator implements StructureGenerator {

    public static final String TYPE = "tavern";
    public static final int VERSION = 2;
    /** The taproom and, over it, the rooms. */
    public static final int FLOORS = 2;
    /** A taproom of at least seven by seven within its walls, under a sloped roof. */
    public static final int MIN_SIZE = 9;
    public static final int MAX_SIZE = HouseGenerator.MAX_SIZE;
    /** How many cells of counter stand before the keeper: theirs and one beside it. */
    static final int COUNTER = 2;
    /** The most tables a taproom is given. */
    static final int MAX_TABLES = 4;
    /** Houses drawn before the lot is given up. */
    static final int HOUSES = 6;
    /** A table keeps this far (in steps) from the door, so the way in stays open. */
    private static final int DOOR_ROOM = 3;
    private static final long NEXT = 0x9E3779B97F4A7C15L;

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
            return new Outcome.Inviable(Phase.PROGRAM, "not a tavern of version " + VERSION);
        }
        if (Palettes.find(recipe.palette()).isEmpty()) {
            return new Outcome.Inviable(Phase.PROGRAM, "no palette " + recipe.palette());
        }
        if (Math.min(recipe.width(), recipe.depth()) < MIN_SIZE || Math.max(recipe.width(), recipe.depth()) > MAX_SIZE) {
            return new Outcome.Inviable(Phase.MASSING, "a tavern is " + MIN_SIZE + " to " + MAX_SIZE + " a side");
        }
        String last = "no house had room for a bar";
        long seed = recipe.seed();
        for (int house = 0; house < HOUSES; house++, seed += NEXT) {
            var asked = new StructureRecipe(HouseGenerator.TYPE, HouseGenerator.VERSION, recipe.width(), recipe.depth(), FLOORS,
                    Math.clamp(recipe.beds(), 1, HouseGenerator.MAX_BEDS), recipe.palette(), seed);
            if (!(new HouseGenerator().shell(asked) instanceof Outcome.Built built)) {
                last = "no house of " + recipe.width() + "x" + recipe.depth();
                continue;
            }
            var taproom = new Taproom(recipe, built.plan());
            if (taproom.bar()) {
                taproom.tables();
                // Then what any room has, round the bar and the tables: the hearth, the kitchen corner, the guests' chests and rugs.
                return new Outcome.Built(Furnishing.furnish(taproom.plan(), Furnishing.Use.TAVERN,
                        Phase.FURNISHING.random(recipe.seed())));
            }
        }
        return new Outcome.Inviable(Phase.INTERIOR, last);
    }

    /** How many tables a taproom has: slabs on its floor with a chair beside them. */
    static int tables(Grid grid) {
        int tables = 0;
        for (int z = 1; z < grid.depth() - 1; z++) {
            for (int x = 1; x < grid.width() - 1; x++) {
                if (grid.role(x, 1, z) == Role.LEDGE && grid.role(x, 0, z) == Role.FLOOR && chairs(grid, x, z) > 0) {
                    tables++;
                }
            }
        }
        return tables;
    }

    private static int chairs(Grid grid, int x, int z) {
        int chairs = 0;
        for (var side : Facing.values()) {
            int cx = x + side.dx();
            int cz = z + side.dz();
            if (grid.role(cx, 1, cz) == Role.STEP && grid.facing(cx, 1, cz) == side) {
                chairs++;
            }
        }
        return chairs;
    }

    /** One piece of furniture: a role at a cell of the taproom's level, turned. */
    private record Piece(int x, int z, Role role, Facing facing) {
    }

    /** The house being furnished: its cells, its anchors, and what keeps it sound. */
    private static final class Taproom {

        private final StructureRecipe recipe;
        private final Grid grid;
        private final Facing front;
        private final List<Anchor> anchors;
        private final Anchor door;

        Taproom(StructureRecipe recipe, StructurePlan house) {
            this.recipe = recipe;
            this.grid = house.grid().copy();
            this.front = house.front();
            this.anchors = new ArrayList<>(house.anchors());
            this.door = house.anchors(Anchor.Kind.ENTRANCE).getFirst();
        }

        StructurePlan plan() {
            return new StructurePlan(recipe, grid, front, List.copyOf(anchors));
        }

        /**
         * The bar at the first wall spot, farthest from the door first, where it fits: a barrel at
         * the wall and one beside it, the keeper's place before them and the counter before the
         * keeper, its own cell and the one beside, so the keeper walks in by the other side.
         */
        boolean bar() {
            for (var wall : wallSpots()) {
                var into = wall.facing();
                var side = into.rotated(1);
                int kx = wall.x() + into.dx();
                int kz = wall.z() + into.dz();
                var keeper = new Anchor(Anchor.Kind.WORK_SPOT, kx, 1, kz, into);
                var pieces = List.of(
                        new Piece(wall.x(), wall.z(), Role.BARREL, into),
                        new Piece(wall.x() + side.dx(), wall.z() + side.dz(), Role.BARREL, into),
                        new Piece(kx + into.dx(), kz + into.dz(), Role.LEDGE, into),
                        new Piece(kx + into.dx() + side.dx(), kz + into.dz() + side.dz(), Role.LEDGE, into));
                if (place(pieces, Optional.of(keeper))) {
                    // A third barrel on the other side, if the wall has room.
                    place(List.of(new Piece(wall.x() - side.dx(), wall.z() - side.dz(), Role.BARREL, into)), Optional.empty());
                    return true;
                }
            }
            return false;
        }

        /** Tables where the floor is free all round, away from the door and the bar, each with its chairs. */
        void tables() {
            int placed = 0;
            for (var cell : tableSpots()) {
                if (placed >= MAX_TABLES) {
                    return;
                }
                // Asked again as each table stands: one just placed takes the room round it.
                if (!apart(cell[0], cell[1])) {
                    continue;
                }
                var pieces = new ArrayList<Piece>();
                pieces.add(new Piece(cell[0], cell[1], Role.LEDGE, Facing.NORTH));
                var across = cell[2] == 0 ? List.of(Facing.WEST, Facing.EAST) : List.of(Facing.NORTH, Facing.SOUTH);
                for (var side : across) {
                    pieces.add(new Piece(cell[0] + side.dx(), cell[1] + side.dz(), Role.STEP, side));
                }
                if (place(pieces, Optional.empty())) {
                    placed++;
                }
            }
        }

        /** Places the pieces (and the anchor) if every cell is free floor and the house stays sound; else leaves it as it was. */
        private boolean place(List<Piece> pieces, Optional<Anchor> anchor) {
            if (!pieces.stream().allMatch(piece -> free(piece.x(), piece.z()))
                    || anchor.filter(spot -> !free(spot.x(), spot.z())).isPresent()) {
                return false;
            }
            pieces.forEach(piece -> grid.set(piece.x(), 1, piece.z(), piece.role(), piece.facing()));
            anchor.ifPresent(anchors::add);
            if (VoxelValidator.check(plan(), List.of(AgentProfile.VILLAGER, AgentProfile.PLAYER)).isEmpty()) {
                return true;
            }
            pieces.forEach(piece -> grid.set(piece.x(), 1, piece.z(), Role.CLEAR));
            anchor.ifPresent(anchors::remove);
            return false;
        }

        /** A cell of the taproom with nothing in it yet, not beside the door. */
        private boolean free(int x, int z) {
            return grid.holds(x, 1, z) && grid.role(x, 1, z) == Role.CLEAR && grid.role(x, 0, z) == Role.FLOOR
                    && steps(x, z) > 1;
        }

        private int steps(int x, int z) {
            return Math.abs(x - door.x()) + Math.abs(z - door.z());
        }

        /** Free cells against a wall, facing into the room, the farthest from the door first. */
        private List<Anchor> wallSpots() {
            var spots = new ArrayList<Anchor>();
            for (int z = 1; z < grid.depth() - 1; z++) {
                for (int x = 1; x < grid.width() - 1; x++) {
                    if (!free(x, z)) {
                        continue;
                    }
                    for (var side : Facing.values()) {
                        if (wall(grid.role(x + side.dx(), 1, z + side.dz()))) {
                            spots.add(new Anchor(Anchor.Kind.WORK_SPOT, x, 1, z, side.rotated(2)));
                            break;
                        }
                    }
                }
            }
            spots.sort(Comparator.<Anchor>comparingInt(spot -> -steps(spot.x(), spot.z()))
                    .thenComparingInt(Anchor::z).thenComparingInt(Anchor::x));
            return spots;
        }

        /**
         * Cells a table may stand on: free, with free floor round it (so it stands apart), far
         * enough from the door; the chairs go across the room's shorter way ({@code [x, z, 0]} for
         * chairs west and east, {@code 1} for north and south). Nearest the room's middle first.
         */
        private List<int[]> tableSpots() {
            var spots = new ArrayList<int[]>();
            int across = grid.width() <= grid.depth() ? 0 : 1;
            for (int z = 2; z < grid.depth() - 2; z++) {
                for (int x = 2; x < grid.width() - 2; x++) {
                    if (steps(x, z) >= DOOR_ROOM && apart(x, z)) {
                        spots.add(new int[] {x, z, across});
                    }
                }
            }
            int midX = grid.width() / 2;
            int midZ = grid.depth() / 2;
            spots.sort(Comparator.<int[]>comparingInt(spot -> Math.abs(spot[0] - midX) + Math.abs(spot[1] - midZ))
                    .thenComparingInt(spot -> spot[1]).thenComparingInt(spot -> spot[0]));
            return spots;
        }

        /** The cell and the eight round it are free floor: a table there touches nothing. */
        private boolean apart(int x, int z) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    if (!free(x + dx, z + dz)) {
                        return false;
                    }
                }
            }
            return true;
        }

        private static boolean wall(Role role) {
            return role == Role.BASE || role == Role.WALL || role == Role.POST || role == Role.CHIMNEY || role == Role.WINDOW;
        }
    }
}
