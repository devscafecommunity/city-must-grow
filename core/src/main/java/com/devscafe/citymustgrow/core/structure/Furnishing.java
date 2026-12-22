package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.core.building.Facing;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * What stands in the rooms of a structure once its walls, doors, stairs, beds and lights are
 * settled: one pass for every generator that has rooms. It finds the rooms (the floor closed in
 * behind the doors, {@link Indoors}, a room per level and per stretch of floor one walks without a
 * door) and furnishes each by what it is for, in small arrangements that read as one thing: a
 * hearth before the chimney, a table with its seats against a wall, a chest and a work table in a
 * corner, a chest at the foot of a bed, a rug in the floor left free.
 *
 * <p>Nothing it puts is in the way. The cells beside a door, round a stair's foot and head and
 * before what is worked at stay free; every arrangement is taken back if it cuts the room's floor
 * in two or leaves a bed with no cell to get up into; a share of the floor ({@link #ROOM_TO_WALK})
 * is always left to walk on. Nothing is a villager's job site, nothing a bed (the village counts
 * its people by those), nothing burns: the hearth's logs are laid, not lit.
 *
 * <p>How much a room gets is the palette's {@link Palettes.Tier}: wealth shows inside as it shows
 * outside. It draws from a stream of its own ({@link Phase#FURNISHING}), so what was decided
 * before stays as it was.
 */
public final class Furnishing {

    /** What the structure is, which says what its rooms are for. */
    public enum Use {
        /** A living room with a hearth below, bedrooms wherever the beds are. */
        HOUSE(false, 2, true),
        /** A common room with a hearth and a kitchen behind the bar, guest rooms off a corridor above. */
        TAVERN(false, 1, false),
        /** A council table with its seats, the archive's cases and chests along the walls. */
        HALL(false, 0, false),
        /** A tally table by the stacks, shelves over a chest. */
        STOREHOUSE(true, 0, false),
        /** A mess table, a chest at the foot of each bunk, racks on the walls. */
        GARRISON(false, 0, false),
        /** A runner up the aisle between the pews; nothing else is the congregation's to move. */
        CHURCH(true, 0, false);

        /** Whether the way in runs on clear to the far wall: carts are driven up a storehouse, a procession walks up a church. */
        private final boolean aisle;
        /** How many beds a room shut off upstairs is for (a couple's or the children's room, a guest's); none where a storey is not divided. */
        private final int bedsToARoom;
        /** Whether the room the stairs come up into is slept in too (a house's), or left a passage (a tavern's landing). */
        private final boolean landingSleeps;

        Use(boolean aisle, int bedsToARoom, boolean landingSleeps) {
            this.aisle = aisle;
            this.bedsToARoom = bedsToARoom;
            this.landingSleeps = landingSleeps;
        }
    }

    /** The share of the floor that stays free to walk on, whatever the room could still take. */
    public static final double ROOM_TO_WALK = 0.55;
    /** A stretch of floor smaller than this is a landing or a cupboard, not a room. */
    static final int SMALLEST_ROOM = 4;
    /** How far inside a door nothing stands, where the way in is not an aisle. */
    private static final int WAY_IN = 2;
    /** A rug of one cell is not a runner. */
    private static final int SHORTEST_RUNNER = 2;
    /** The two ways a strip of floor or a wall of boards runs. */
    private static final List<Facing> ALONG = List.of(Facing.EAST, Facing.SOUTH);

    /** The roles this pass puts, the hearth's oven and the work table included: what {@link Measures} counts as furnishings. */
    static final Set<Role> PIECES = EnumSet.of(Role.TABLE, Role.SEAT, Role.CHEST, Role.CARPET, Role.CARPET_B, Role.CARPET_C,
            Role.HEARTH, Role.HOOD, Role.BOOKSHELF, Role.FURNACE, Role.CRAFTING_TABLE, Role.SHELF, Role.POT, Role.LANTERN,
            Role.LAMP);
    /** What the pass divides a storey with, and the light it gives a room it has shut off. */
    static final Set<Role> DIVIDERS = EnumSet.of(Role.PARTITION, Role.INNER_DOOR_LOWER, Role.INNER_DOOR_UPPER, Role.LIGHT);
    /** A room cut off from a storey keeps at least this much floor, and so does what is left. */
    static final int SMALLEST_CUT = 6;
    static final List<Role> RUGS = List.of(Role.CARPET, Role.CARPET_B, Role.CARPET_C);

    /** What a room's floor is made of: not the top of a table, a stair or a stack. */
    private static final Set<Role> GROUNDS = EnumSet.of(Role.FLOOR, Role.PAVING, Role.DECK, Role.MASONRY, Role.DRESSED,
            Role.PLINTH, Role.BEAM, Role.TRACK);

    /** A cell of a room, at the room's level. */
    record Spot(int x, int z) {

        Spot towards(Facing facing) {
            return new Spot(x + facing.dx(), z + facing.dz());
        }

        int distanceTo(Spot other) {
            return Math.abs(x - other.x) + Math.abs(z - other.z);
        }
    }

    private record Piece(Spot at, Role role, Facing facing) {
    }

    /** A free cell against a wall, and the way from it to the wall. */
    private record WallSpot(Spot at, Facing wall) {
    }

    /** A room: the floor one walks at level {@code y} without going through a door. */
    static final class Room {

        final int y;
        final Set<Spot> cells = new LinkedHashSet<>();
        final List<Anchor> beds = new ArrayList<>();

        Room(int y) {
            this.y = y;
        }
    }

    private final StructurePlan plan;
    private final Use use;
    private final List<Anchor> anchors;
    /** The cells round a stair's foot and head: the room they are in is the one the others open onto. */
    private final boolean[] landing;
    private Grid grid;
    private final Set<Indoors.Cell> indoors;
    private final boolean[] kept;
    private final SimRandom random;
    private final int wealth;
    /** The floor of the rooms and how much of it is still walked on, as {@link Measures} counts them. */
    private int floor;
    private int walked;
    /** The rug of the room being furnished: one of the palette's three. */
    private Role rug = Role.CARPET;

    private Furnishing(StructurePlan plan, Use use, SimRandom random) {
        this.plan = plan;
        this.use = use;
        this.grid = plan.grid().copy();
        this.indoors = Indoors.of(plan);
        this.kept = new boolean[grid.size()];
        this.landing = new boolean[grid.size()];
        this.anchors = new ArrayList<>(plan.anchors());
        this.random = random;
        this.wealth = Palettes.tier(plan.recipe().palette()).ordinal();
        var measures = Measures.of(plan);
        this.floor = (int) Math.round(measures.get(Measures.FLOOR));
        this.walked = (int) Math.round(measures.get(Measures.FREE_FLOOR) * floor);
        keep();
    }

    /**
     * The plan with its rooms furnished for {@code use}; the plan as it was if nothing could be
     * put, or if what was put broke one of the structure's checks.
     */
    public static StructurePlan furnish(StructurePlan plan, Use use, SimRandom random) {
        var pass = new Furnishing(plan, use, random);
        if (pass.rooms().isEmpty()) {
            return plan;
        }
        if (use.bedsToARoom > 0) {
            pass.divide();
        }
        var rooms = pass.rooms();
        int ground = rooms.stream().mapToInt(room -> room.y).min().orElse(1);
        var largest = rooms.stream().max(Comparator.comparingInt(room -> room.cells.size())).orElseThrow();
        for (var room : rooms) {
            pass.rug = RUGS.get(room == rooms.getFirst() ? 0 : random.nextInt(RUGS.size()));
            switch (use) {
                case HOUSE, TAVERN -> pass.room(room, room.y == ground);
                case HALL -> pass.hall(room, room == largest);
                case STOREHOUSE -> pass.storehouse(room, room == largest);
                case GARRISON -> pass.garrison(room);
                case CHURCH -> pass.church(room, room == largest);
            }
        }
        var furnished = new StructurePlan(plan.recipe(), pass.grid, plan.front(), pass.anchors);
        return sound(furnished) ? furnished : plan;
    }

    private static boolean sound(StructurePlan plan) {
        return VoxelValidator.check(plan, List.of(AgentProfile.VILLAGER, AgentProfile.PLAYER)).isEmpty();
    }

    /** The rooms of a plan, from the ground up: what the pass furnishes, for those who measure it. */
    static List<Room> rooms(StructurePlan plan) {
        return new Furnishing(plan, Use.HOUSE, SimRandom.seeded(0)).rooms();
    }

    // ---------------------------------------------------------------- the rooms

    private void room(Room room, boolean ground) {
        boolean living = ground || (room.beds.isEmpty() && !corridor(room) && use == Use.HOUSE);
        boolean fireplace = living && hearth(room);
        if (living && !fireplace) {
            // No chimney to lay a fire under (a flat roof): a closed oven against a wall, under a hood.
            oven(room);
        }
        boolean bedsides = bedsides(room);
        if (living) {
            var table = table(room, wealth >= 1 && room.cells.size() >= 20, wealth >= 1);
            // The oven by the work table, in a house whose fire is an open one.
            stores(room, use == Use.TAVERN ? 3 : 1 + wealth, fireplace && (wealth >= 1 || use == Use.TAVERN));
            if (use == Use.TAVERN) {
                table(room, false, true);
                lamps(room);
            }
            if (wealth >= 1) {
                shelves(room, wealth);
            }
            // The rug before the table, where one sits; in the middle of a room without one.
            rug(room, 2 + Math.min(wealth, 1), 2 + wealth / 2, table.orElse(centre(room)));
        } else if (room.beds.isEmpty()) {
            // A passage, or the landing the guests' rooms open onto.
            runner(passage(room), room);
        } else {
            if (!bedsides) {
                // Beds side by side with the wall at their heads: a chest at a foot would shut one in.
                chest(room);
            }
            if (wealth >= 2) {
                // A writing table by the wall.
                table(room, false, false);
            }
            if (wealth >= 1) {
                shelves(room, 1);
            }
        }
        if (!living && !room.beds.isEmpty()) {
            // A rug to step out of bed onto.
            var bed = room.beds.getFirst();
            rug(room, 2, 1 + Math.min(wealth, 1) + (room.cells.size() >= 16 ? 1 : 0), new Spot(bed.x(), bed.z()));
        }
    }

    /** A hall: the council's table in the middle of its great room, the archive along its walls. */
    private void hall(Room room, boolean great) {
        bedsides(room);
        if (great) {
            var table = council(room, 5);
            shelves(room, 2);
            stores(room, 2, false);
            shelves(room, 2);
            rug(room, 3, 3, table.orElse(centre(room)));
        } else if (room.cells.size() >= 9) {
            table(room, false, true);
            shelves(room, 1);
            rug(room, 2, 2, centre(room));
        }
    }

    /** A storehouse: the tally table by the stacks, a chest with a shelf over it. */
    private void storehouse(Room room, boolean great) {
        if (great) {
            table(room, false, false);
            stores(room, 1, false);
        }
    }

    /** A garrison: a chest at the foot of each bunk, the mess table, the stores. */
    private void garrison(Room room) {
        bedsides(room);
        if (room.cells.size() >= 12) {
            if (council(room, 3).isEmpty()) {
                table(room, true, true);
            }
            stores(room, 2, false);
        }
    }

    /** A church: a runner up the aisle, from the door towards the altar. */
    private void church(Room room, boolean great) {
        if (great) {
            runner(aisle(room), room);
        }
    }

    /** Whether the room is a passage: nowhere wider than two. */
    private static boolean corridor(Room room) {
        int minX = room.cells.stream().mapToInt(Spot::x).min().orElse(0);
        int maxX = room.cells.stream().mapToInt(Spot::x).max().orElse(0);
        int minZ = room.cells.stream().mapToInt(Spot::z).min().orElse(0);
        int maxZ = room.cells.stream().mapToInt(Spot::z).max().orElse(0);
        return Math.min(maxX - minX, maxZ - minZ) < 2;
    }

    /** A runner: a rug one wide along the strip, never a single cell of it. */
    private boolean runner(List<Spot> strip, Room room) {
        if (strip.size() < SHORTEST_RUNNER) {
            return false;
        }
        strip.forEach(spot -> grid.set(spot.x(), room.y, spot.z(), rug));
        return true;
    }

    /** The bare floor from {@code from} straight on. */
    private List<Spot> strip(Room room, Spot from, Facing along) {
        var strip = new ArrayList<Spot>();
        for (var spot = from; bare(room, spot, 1, 1); spot = spot.towards(along)) {
            strip.add(spot);
        }
        return strip;
    }

    /** The longest straight strip of bare floor in the room, the one nearest its middle among the longest, less a cell of floor at each end. */
    private List<Spot> passage(Room room) {
        var middle = centre(room);
        var nearest = Comparator.<List<Spot>>comparingInt(List::size)
                .thenComparing(strip -> -strip.get(strip.size() / 2).distanceTo(middle));
        var longest = room.cells.stream()
                .flatMap(start -> ALONG.stream()
                        .filter(along -> !bare(room, start.towards(along.rotated(2)), 1, 1))
                        .map(along -> strip(room, start, along)))
                .filter(strip -> !strip.isEmpty())
                .reduce((best, strip) -> nearest.compare(strip, best) > 0 ? strip : best)
                .orElse(List.of());
        return longest.size() < 2 ? List.of() : longest.subList(1, longest.size() - 1);
    }

    /** The aisle: the bare floor from the way in straight on, less the cell inside the door. */
    private List<Spot> aisle(Room room) {
        return plan.anchors(Anchor.Kind.ENTRANCE).stream().findFirst()
                .map(door -> {
                    var in = door.facing().rotated(2);
                    return strip(room, new Spot(door.x(), door.z()).towards(in).towards(in), in);
                })
                .orElse(List.of());
    }

    /**
     * A table standing free in the room, {@code length} boards long (or what fits, down to two)
     * along the room's longer way, with a seat at each board on both sides: where a council sits,
     * or a mess eats. Where it stands, if it does.
     */
    private Optional<Spot> council(Room room, int length) {
        var middle = centre(room);
        int minX = room.cells.stream().mapToInt(Spot::x).min().orElse(0);
        int maxX = room.cells.stream().mapToInt(Spot::x).max().orElse(0);
        int minZ = room.cells.stream().mapToInt(Spot::z).min().orElse(0);
        int maxZ = room.cells.stream().mapToInt(Spot::z).max().orElse(0);
        var along = maxX - minX >= maxZ - minZ ? Facing.EAST : Facing.SOUTH;
        for (int boards = length; boards >= 2; boards--) {
            var starts = new ArrayList<>(room.cells);
            int half = boards / 2;
            var from = new Spot(middle.x() - half * along.dx(), middle.z() - half * along.dz());
            starts.sort(Comparator.comparingInt(spot -> spot.distanceTo(from)));
            for (var start : starts.subList(0, Math.min(starts.size(), 12))) {
                var pieces = new ArrayList<Piece>();
                var spot = start;
                for (int board = 0; board < boards; board++, spot = spot.towards(along)) {
                    pieces.add(new Piece(spot, Role.TABLE, along));
                    for (var side : List.of(along.rotated(1), along.rotated(3))) {
                        pieces.add(new Piece(spot.towards(side), Role.SEAT, side));
                    }
                }
                if (place(room, pieces)) {
                    light(room, start.towards(along));
                    return Optional.of(start.towards(along));
                }
            }
        }
        return Optional.empty();
    }

    /** A lantern hung from the ceiling over the middle of a common room, where the ceiling is high enough to walk under it. */
    private void lamps(Room room) {
        var middle = centre(room);
        var spots = new ArrayList<>(room.cells);
        spots.sort(Comparator.comparingInt(spot -> spot.distanceTo(middle)));
        for (var spot : spots.subList(0, Math.min(spots.size(), 9))) {
            int y = room.y + 2;
            if (open(spot.x(), y, spot.z()) && grid.role(spot.x(), y + 1, spot.z()) == Role.FLOOR
                    && grid.role(spot.x(), room.y, spot.z()).matter() == Role.Matter.OPEN) {
                grid.set(spot.x(), y, spot.z(), Role.LAMP);
                return;
            }
        }
    }

    /** A pot of flowers on the table at the spot where a window is over it; else a lantern, in a house that can afford the oil. */
    private void light(Room room, Spot table) {
        int y = room.y + 1;
        if (grid.role(table.x(), room.y, table.z()) != Role.TABLE || !open(table.x(), y, table.z())) {
            return;
        }
        if (windowed(table, y)) {
            grid.set(table.x(), y, table.z(), Role.POT);
        } else if (wealth >= 1) {
            grid.set(table.x(), y, table.z(), Role.LANTERN);
        }
    }

    /** Whether a window is in a wall beside the cell, at the level {@code y}. */
    private boolean windowed(Spot spot, int y) {
        for (var side : Facing.values()) {
            var beyond = spot.towards(side);
            var role = grid.role(beyond.x(), y, beyond.z());
            if (role == Role.WINDOW || role == Role.STAINED) {
                return true;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- the partitions

    /**
     * Divides the upper storeys into rooms: a wall of boards from wall to wall with a door in it,
     * cutting beds off from the room the stairs come up into (a house: a bedroom for each pair of
     * beds; a tavern: a room for each guest, all opening onto the landing, which is left a
     * passage). Each room so made gets a light of its own. Taken back whole if the structure is
     * no longer sound with it.
     */
    private void divide() {
        var before = grid.copy();
        var places = new ArrayList<>(anchors);
        int ground = rooms().stream().mapToInt(room -> room.y).min().orElse(1);
        boolean cut = true;
        for (int round = 0; cut && round < 6; round++) {
            cut = false;
            for (var room : rooms()) {
                if (room.y > ground && cut(room)) {
                    cut = true;
                    break;
                }
            }
        }
        if (!sound(new StructurePlan(plan.recipe(), grid, plan.front(), anchors))) {
            grid = before;
            anchors.clear();
            anchors.addAll(places);
        }
    }

    /** A wall of boards across a room and the door in it: the part it leaves with the stairs, and the part it shuts off. */
    private record Cut(List<Spot> wall, Spot door, Facing across, Set<Spot> near, Set<Spot> far, int score) {
    }

    /** Cuts a room in two with the best wall there is for it; false if it is to stay whole. */
    private boolean cut(Room room) {
        if (room.beds.size() <= (use.landingSleeps ? use.bedsToARoom : 0)) {
            return false;
        }
        var cut = room.cells.stream()
                .filter(spot -> landing[grid.index(spot.x(), room.y, spot.z())])
                .findFirst()
                .flatMap(home -> room.cells.stream()
                        .flatMap(from -> ALONG.stream().map(along -> cut(room, home, from, along)))
                        .flatMap(Optional::stream)
                        .reduce((best, other) -> other.score() < best.score() ? other : best));
        cut.ifPresent(found -> build(room, found));
        return cut.isPresent();
    }

    /**
     * The wall from the solid behind {@code from} straight {@code along} to the next solid, if it
     * makes two rooms that work: each big enough and in one piece, beds behind it (and before it,
     * where the landing is slept in), a place for a door with floor on both sides, and every bed
     * still walked to from the stairs. The nearer its far room is to the beds it is for, and the
     * evener the two parts (or the smaller the guest's room), the better.
     */
    private Optional<Cut> cut(Room room, Spot home, Spot from, Facing along) {
        var behind = from.towards(along.rotated(2));
        if (room.cells.contains(behind) || !grid.role(behind.x(), room.y, behind.z()).solid()) {
            return Optional.empty();
        }
        var wall = new ArrayList<Spot>();
        var end = from;
        for (; wallable(room, end); end = end.towards(along)) {
            wall.add(end);
        }
        if (wall.size() < 2 || room.cells.contains(end) || !grid.role(end.x(), room.y, end.z()).solid()) {
            return Optional.empty();
        }
        var near = reach(room, home, wall);
        var far = new LinkedHashSet<>(room.cells);
        far.removeAll(wall);
        far.removeAll(near);
        if (near.size() < SMALLEST_CUT || far.size() < SMALLEST_CUT || !reach(room, far.iterator().next(), wall).equals(far)) {
            return Optional.empty();
        }
        int bedsFar = (int) room.beds.stream().filter(bed -> far.contains(new Spot(bed.x(), bed.z()))).count();
        if (bedsFar == 0 || (use.landingSleeps && bedsFar == room.beds.size()) || walked - wall.size() < ROOM_TO_WALK * floor) {
            return Optional.empty();
        }
        var across = along.rotated(1);
        int evenness = use.landingSleeps ? Math.abs(near.size() - far.size()) : far.size();
        return wall.stream()
                .filter(spot -> bare(room, spot.towards(across), 1, 1) && bare(room, spot.towards(across.rotated(2)), 1, 1))
                .min(Comparator.comparingInt(spot -> spot.distanceTo(home)))
                .filter(door -> bedsBeside(room, walked(List.of(home),
                        spot -> spot.equals(door) || (walkable(room, spot) && !wall.contains(spot)))))
                .map(door -> new Cut(wall, door, across, near, far, 20 * Math.abs(bedsFar - use.bedsToARoom) + evenness));
    }

    /** Raises the wall to the ceiling, hangs its door, keeps the floor before and behind the door free, and lights both parts. */
    private void build(Room room, Cut cut) {
        for (var spot : cut.wall()) {
            for (int y = room.y; grid.role(spot.x(), y, spot.z()) == Role.CLEAR
                    && indoors.contains(new Indoors.Cell(spot.x(), y, spot.z())); y++) {
                grid.set(spot.x(), y, spot.z(), Role.PARTITION);
            }
        }
        var door = cut.door();
        grid.set(door.x(), room.y, door.z(), Role.INNER_DOOR_LOWER, cut.across());
        grid.set(door.x(), room.y + 1, door.z(), Role.INNER_DOOR_UPPER, cut.across());
        keep(door.towards(cut.across()), room.y);
        keep(door.towards(cut.across().rotated(2)), room.y);
        // The boards stand on floor that was walked on; the door's sill is floor still, but not to stand on.
        floor -= cut.wall().size() - 1;
        walked -= cut.wall().size();
        lit(room, cut.near());
        lit(room, cut.far());
    }

    /** Whether a partition may stand on the cell: bare floor of the room, not kept free, with air over it to build in. */
    private boolean wallable(Room room, Spot spot) {
        return free(room, spot) && grid.role(spot.x(), room.y + 1, spot.z()) == Role.CLEAR
                && indoors.contains(new Indoors.Cell(spot.x(), room.y + 1, spot.z()));
    }

    /** The cells of the room one gets to from {@code from} without crossing {@code wall}, furniture and all. */
    private static Set<Spot> reach(Room room, Spot from, List<Spot> wall) {
        var reached = new LinkedHashSet<Spot>();
        var queue = new ArrayDeque<Spot>();
        reached.add(from);
        queue.add(from);
        while (!queue.isEmpty()) {
            var spot = queue.poll();
            for (var side : Facing.values()) {
                var next = spot.towards(side);
                if (room.cells.contains(next) && !wall.contains(next) && reached.add(next)) {
                    queue.add(next);
                }
            }
        }
        return reached;
    }

    /** A light for the part of a divided room that has none: in a corner if it has a free one. */
    private void lit(Room room, Set<Spot> part) {
        Spot best = null;
        int bestWalls = -1;
        for (var spot : part) {
            var role = grid.role(spot.x(), room.y, spot.z());
            if (role == Role.LIGHT) {
                return;
            }
            if (role != Role.CLEAR || kept[grid.index(spot.x(), room.y, spot.z())]) {
                continue;
            }
            int walls = 0;
            for (var side : Facing.values()) {
                var beyond = spot.towards(side);
                walls += grid.role(beyond.x(), room.y, beyond.z()).solid() ? 1 : 0;
            }
            if (walls > bestWalls) {
                bestWalls = walls;
                best = spot;
            }
        }
        if (best != null) {
            grid.set(best.x(), room.y, best.z(), Role.LIGHT);
            anchors.add(new Anchor(Anchor.Kind.LIGHT, best.x(), room.y, best.z(), Facing.NORTH));
        }
    }

    // ---------------------------------------------------------------- the arrangements

    /**
     * The fireplace: logs laid on the floor before the chimney, a hood of the chimney's stone over
     * them, held by the stack; in a richer house a jamb of the same stone at each side.
     */
    private boolean hearth(Room room) {
        for (var spot : room.cells) {
            for (var wall : Facing.values()) {
                var stack = spot.towards(wall);
                if (grid.role(stack.x(), room.y, stack.z()) != Role.CHIMNEY) {
                    continue;
                }
                var into = wall.rotated(2);
                if (!place(room, List.of(new Piece(spot, Role.HEARTH, into)))) {
                    continue;
                }
                keep(spot.towards(into), room.y);
                int hood = room.y + 2;
                if (open(spot.x(), hood, spot.z()) && grid.role(stack.x(), hood, stack.z()) == Role.CHIMNEY) {
                    grid.set(spot.x(), hood, spot.z(), Role.HOOD);
                }
                for (var side : List.of(wall.rotated(1), wall.rotated(3))) {
                    var beside = spot.towards(side);
                    if (wealth >= 1 && room.cells.size() >= 20 && against(room, beside, wall)) {
                        place(room, List.of(new Piece(beside, Role.HOOD, into)));
                    }
                }
                return true;
            }
        }
        return false;
    }

    private boolean oven(Room room) {
        for (var spot : ordered(room)) {
            var into = spot.wall().rotated(2);
            if (windowed(spot.at(), room.y + 1) || !place(room, List.of(new Piece(spot.at(), Role.FURNACE, into)))) {
                continue;
            }
            keep(spot.at().towards(into), room.y);
            if (open(spot.at().x(), room.y + 1, spot.at().z())) {
                grid.set(spot.at().x(), room.y + 1, spot.at().z(), Role.HOOD);
            }
            return true;
        }
        return false;
    }

    /**
     * A table against a wall with a seat at each end ({@code longer}: two boards; {@code facing}:
     * a third seat before it); with one seat where the wall has no room for two. The floor before
     * it, if it stands.
     */
    private Optional<Spot> table(Room room, boolean longer, boolean facing) {
        var spots = ordered(room);
        for (var spot : spots) {
            var along = spot.wall().rotated(1);
            var back = along.rotated(2);
            var into = spot.wall().rotated(2);
            var pieces = new ArrayList<Piece>();
            pieces.add(new Piece(spot.at(), Role.TABLE, into));
            var end = spot.at();
            if (longer) {
                end = end.towards(along);
                pieces.add(new Piece(end, Role.TABLE, into));
            }
            pieces.add(new Piece(end.towards(along), Role.SEAT, along));
            pieces.add(new Piece(spot.at().towards(back), Role.SEAT, back));
            if (place(room, pieces)) {
                if (facing) {
                    place(room, List.of(new Piece(spot.at().towards(into), Role.SEAT, into)));
                }
                light(room, spot.at());
                return Optional.of(spot.at().towards(into).towards(into));
            }
        }
        if (longer) {
            return table(room, false, facing);
        }
        for (var spot : spots) {
            for (var along : List.of(spot.wall().rotated(1), spot.wall().rotated(3))) {
                if (place(room, List.of(new Piece(spot.at(), Role.TABLE, spot.wall().rotated(2)),
                        new Piece(spot.at().towards(along), Role.SEAT, along)))) {
                    light(room, spot.at());
                    return Optional.of(spot.at().towards(spot.wall().rotated(2)));
                }
            }
        }
        return Optional.empty();
    }

    /**
     * The stores: a chest in a corner and the work table beside it (and the oven, where there is
     * {@code cooking}), as many chests more along the wall as {@code chests} says, and in a richer
     * house a shelf on the wall over the work table.
     */
    private boolean stores(Room room, int chests, boolean cooking) {
        var spots = new ArrayList<>(ordered(room));
        // Corners first: a spot that has a wall at its side too.
        spots.sort(Comparator.comparingInt(spot -> cornered(room, spot) ? 0 : 1));
        for (var spot : spots) {
            var into = spot.wall().rotated(2);
            for (var along : List.of(spot.wall().rotated(1), spot.wall().rotated(3))) {
                var bench = spot.at().towards(along);
                if (!against(room, bench, spot.wall()) || !place(room, List.of(new Piece(spot.at(), Role.CHEST, into),
                        new Piece(bench, Role.CRAFTING_TABLE, into)))) {
                    continue;
                }
                keep(spot.at().towards(into), room.y);
                if (wealth >= 1) {
                    shelf(bench, room.y + 1, spot.wall());
                }
                var next = bench;
                for (int more = cooking ? 0 : 1; more < chests; more++) {
                    next = next.towards(along);
                    var role = more == 0 ? Role.FURNACE : Role.CHEST;
                    if (!against(room, next, spot.wall()) || !place(room, List.of(new Piece(next, role, into)))) {
                        break;
                    }
                    keep(next.towards(into), room.y);
                }
                return true;
            }
        }
        return false;
    }

    /** A shelf on the wall over what stands at the spot, where the wall has no window there. */
    private void shelf(Spot under, int y, Facing wall) {
        var beyond = under.towards(wall);
        if (open(under.x(), y, under.z()) && grid.role(beyond.x(), y, beyond.z()).solid() && !windowed(under, y)) {
            grid.set(under.x(), y, under.z(), Role.SHELF, wall.rotated(2));
        }
    }

    /** Book cases side by side against a wall, two high in a richer house where no window is behind them. */
    private boolean shelves(Room room, int cases) {
        for (var spot : ordered(room)) {
            if (!place(room, List.of(new Piece(spot.at(), Role.BOOKSHELF, spot.wall().rotated(2))))) {
                continue;
            }
            taller(room, spot.at());
            var along = spot.wall().rotated(1);
            var next = spot.at();
            for (int more = 1; more < cases; more++) {
                next = next.towards(along);
                if (!against(room, next, spot.wall())
                        || !place(room, List.of(new Piece(next, Role.BOOKSHELF, spot.wall().rotated(2))))) {
                    break;
                }
                taller(room, next);
            }
            return true;
        }
        return false;
    }

    private void taller(Room room, Spot spot) {
        int y = room.y + 1;
        if (open(spot.x(), y, spot.z()) && !windowed(spot, y)) {
            grid.set(spot.x(), y, spot.z(), Role.BOOKSHELF);
        }
    }

    /** What each sleeper of the room keeps by the bed; whether any of them has it. */
    private boolean bedsides(Room room) {
        boolean any = false;
        for (var bed : room.beds) {
            any |= bedside(room, bed);
        }
        return any;
    }

    /**
     * A chest at the foot of the bed; a table at its head where the foot has no room, and in a
     * richer house as well. Whether the bed got either.
     */
    private boolean bedside(Room room, Anchor bed) {
        var foot = new Spot(bed.x(), bed.z());
        var away = bed.facing().rotated(2);
        boolean chest = place(room, List.of(new Piece(foot.towards(away), Role.CHEST, away)));
        if (chest && wealth == 0) {
            return true;
        }
        var head = foot.towards(bed.facing());
        for (var side : List.of(bed.facing().rotated(1), bed.facing().rotated(3))) {
            if (place(room, List.of(new Piece(head.towards(side), Role.TABLE, away)))) {
                if (wealth >= 2) {
                    light(room, head.towards(side));
                }
                return true;
            }
        }
        return chest;
    }

    /** One chest against a wall, with the floor before it kept to open it from. */
    private boolean chest(Room room) {
        for (var spot : ordered(room)) {
            var into = spot.wall().rotated(2);
            if (place(room, List.of(new Piece(spot.at(), Role.CHEST, into)))) {
                keep(spot.at().towards(into), room.y);
                return true;
            }
        }
        return false;
    }

    /**
     * A rug of {@code across} by {@code along} (or what of it fits, down to one by two) on floor
     * nothing stands on, as near {@code about} as can be. One walks over it: it may lie on the
     * cells kept free.
     */
    private boolean rug(Room room, int across, int along, Spot about) {
        for (int size = across * along; size >= 2; size--) {
            int[] best = null;
            int bestScore = Integer.MAX_VALUE;
            for (int w = 1; w <= Math.max(across, along); w++) {
                for (int d = 1; d <= Math.max(across, along); d++) {
                    if (w * d != size || Math.min(w, d) > Math.min(across, along)) {
                        continue;
                    }
                    for (var corner : room.cells) {
                        if (!bare(room, corner, w, d)) {
                            continue;
                        }
                        // Twice the distance from the rug's middle to the place it is wanted about.
                        int score = Math.abs(2 * corner.x() + w - 1 - 2 * about.x()) + Math.abs(2 * corner.z() + d - 1 - 2 * about.z());
                        if (score < bestScore) {
                            bestScore = score;
                            best = new int[] {corner.x(), corner.z(), w, d};
                        }
                    }
                }
            }
            if (best != null) {
                for (int dz = 0; dz < best[3]; dz++) {
                    for (int dx = 0; dx < best[2]; dx++) {
                        grid.set(best[0] + dx, room.y, best[1] + dz, rug);
                    }
                }
                return true;
            }
        }
        return false;
    }

    private boolean bare(Room room, Spot corner, int w, int d) {
        for (int dz = 0; dz < d; dz++) {
            for (int dx = 0; dx < w; dx++) {
                var spot = new Spot(corner.x() + dx, corner.z() + dz);
                if (!room.cells.contains(spot) || grid.role(spot.x(), room.y, spot.z()) != Role.CLEAR
                        || grid.role(spot.x(), room.y - 1, spot.z()) == Role.STEP) {
                    return false;
                }
            }
        }
        return true;
    }

    // ---------------------------------------------------------------- what keeps it sound

    /**
     * Puts the pieces if each cell is free floor of the room, the floor left to walk on stays
     * enough and in one piece, and every bed keeps a cell beside it; else leaves the room as it was.
     */
    private boolean place(Room room, List<Piece> pieces) {
        for (var piece : pieces) {
            if (!free(room, piece.at())) {
                return false;
            }
        }
        if (pieces.stream().map(Piece::at).distinct().count() != pieces.size()
                || walked - pieces.size() < ROOM_TO_WALK * floor) {
            return false;
        }
        int before = stretches(room);
        pieces.forEach(piece -> grid.set(piece.at().x(), room.y, piece.at().z(), piece.role(), piece.facing()));
        if (stretches(room) == before && bedsReached(room)) {
            walked -= pieces.size();
            return true;
        }
        pieces.forEach(piece -> grid.set(piece.at().x(), room.y, piece.at().z(), Role.CLEAR));
        return false;
    }

    /**
     * Whether something may be put in the cell over a piece of furniture: empty air of the house,
     * and not kept free (a case of books two high beside a stair stands in the climber's way as
     * one on the floor does).
     */
    private boolean open(int x, int y, int z) {
        return grid.role(x, y, z) == Role.CLEAR && !kept[grid.index(x, y, z)] && indoors.contains(new Indoors.Cell(x, y, z));
    }

    /** Whether the cell is floor of the room with nothing on it, and not one kept free. */
    private boolean free(Room room, Spot spot) {
        return room.cells.contains(spot) && grid.role(spot.x(), room.y, spot.z()) == Role.CLEAR
                && !kept[grid.index(spot.x(), room.y, spot.z())];
    }

    private boolean walkable(Room room, Spot spot) {
        return room.cells.contains(spot) && grid.role(spot.x(), room.y, spot.z()).matter() == Role.Matter.OPEN;
    }

    /** In how many pieces the room's floor one walks on lies. */
    private int stretches(Room room) {
        var seen = new LinkedHashSet<Spot>();
        int stretches = 0;
        for (var start : room.cells) {
            if (!walkable(room, start) || !seen.add(start)) {
                continue;
            }
            stretches++;
            var queue = new ArrayDeque<Spot>();
            queue.add(start);
            while (!queue.isEmpty()) {
                var spot = queue.poll();
                for (var side : Facing.values()) {
                    var next = spot.towards(side);
                    if (walkable(room, next) && seen.add(next)) {
                        queue.add(next);
                    }
                }
            }
        }
        return stretches;
    }

    /**
     * Whether every bed of the room has a cell beside it that is walked to from the room's ways in.
     * A free cell is not enough: beds and a stair's block can close a corner of floor off, and the
     * cell beside a bed there is no way to it.
     */
    private boolean bedsReached(Room room) {
        var waysIn = room.cells.stream().filter(spot -> walkable(room, spot) && kept[grid.index(spot.x(), room.y, spot.z())]).toList();
        return bedsBeside(room, walked(waysIn, spot -> walkable(room, spot)));
    }

    /** The floor walked to from {@code from} over the cells that let one {@code through}. */
    private static Set<Spot> walked(List<Spot> from, Predicate<Spot> through) {
        var reached = new LinkedHashSet<>(from);
        var queue = new ArrayDeque<>(from);
        while (!queue.isEmpty()) {
            var spot = queue.poll();
            for (var side : Facing.values()) {
                var next = spot.towards(side);
                if (through.test(next) && reached.add(next)) {
                    queue.add(next);
                }
            }
        }
        return reached;
    }

    /** Whether every bed of the room has a cell of {@code floor} beside it. */
    private static boolean bedsBeside(Room room, Set<Spot> floor) {
        return room.beds.stream().allMatch(bed -> beside(bed).anyMatch(floor::contains));
    }

    /** The cells round a bed, its foot and its head. */
    private static Stream<Spot> beside(Anchor bed) {
        var foot = new Spot(bed.x(), bed.z());
        return Stream.of(foot, foot.towards(bed.facing())).flatMap(cell -> Arrays.stream(Facing.values()).map(cell::towards));
    }

    /**
     * Whether the cell is the room's and a wall stands beside it on the {@code wall} side: solid as
     * high as one stands, not a counter or a stair's block (what is put against it leans on it, and
     * a hood over an oven hangs from it).
     */
    private boolean against(Room room, Spot spot, Facing wall) {
        var beyond = spot.towards(wall);
        return room.cells.contains(spot) && !room.cells.contains(beyond) && grid.role(beyond.x(), room.y, beyond.z()).solid()
                && grid.role(beyond.x(), room.y + 1, beyond.z()).solid();
    }

    private boolean cornered(Room room, WallSpot spot) {
        return against(room, spot.at(), spot.wall().rotated(1)) || against(room, spot.at(), spot.wall().rotated(3));
    }

    /** The free cells against a wall, each with the way to its wall, in the room's order. */
    private List<WallSpot> wallSpots(Room room) {
        var spots = new ArrayList<WallSpot>();
        for (var spot : room.cells) {
            for (var wall : Facing.values()) {
                if (free(room, spot) && against(room, spot, wall)) {
                    spots.add(new WallSpot(spot, wall));
                }
            }
        }
        return spots;
    }

    /** The free cells against a wall in the seed's order, those of the wall facing the door first and those of the door's wall last. */
    private List<WallSpot> ordered(Room room) {
        var spots = new ArrayList<>(shuffled(wallSpots(room)));
        var front = plan.front();
        spots.sort(Comparator.comparingInt(spot -> spot.wall() == front ? 2 : spot.wall() == front.rotated(2) ? 0 : 1));
        return spots;
    }

    private <T> List<T> shuffled(List<T> list) {
        var shuffled = new ArrayList<>(list);
        for (int last = shuffled.size() - 1; last > 0; last--) {
            int other = random.nextInt(last + 1);
            var held = shuffled.get(last);
            shuffled.set(last, shuffled.get(other));
            shuffled.set(other, held);
        }
        return shuffled;
    }

    private static Spot centre(Room room) {
        int x = 0;
        int z = 0;
        for (var spot : room.cells) {
            x += spot.x();
            z += spot.z();
        }
        return new Spot(Math.round((float) x / room.cells.size()), Math.round((float) z / room.cells.size()));
    }

    /**
     * The cells nothing may stand on: beside every door, the way in (two deep, or all the way to
     * the far wall where it is an aisle), round the foot and the head of every stair, where one
     * stands to work, and beside what is worked at or opened.
     */
    private void keep() {
        for (int y = 1; y < grid.height(); y++) {
            for (int z = 0; z < grid.depth(); z++) {
                for (int x = 0; x < grid.width(); x++) {
                    var role = grid.role(x, y, z);
                    if (role.matter() == Role.Matter.DOOR) {
                        for (var side : Facing.values()) {
                            keep(new Spot(x, z).towards(side), y);
                        }
                    }
                    if (role == Role.STEP || role == Role.MASONRY_STAIR) {
                        keep(new Spot(x, z), y + 1);
                        for (var side : Facing.values()) {
                            var beside = new Spot(x, z).towards(side);
                            keep(beside, y);
                            keep(beside, y + 1);
                            if (grid.holds(beside.x(), y + 1, beside.z())) {
                                landing[grid.index(beside.x(), y + 1, beside.z())] = true;
                            }
                        }
                    }
                }
            }
        }
        for (var anchor : anchors) {
            var at = new Spot(anchor.x(), anchor.z());
            switch (anchor.kind()) {
                case ENTRANCE -> wayIn(at, anchor.facing().rotated(2), anchor.y());
                case WORK_SPOT, LOOKOUT, MUSTER -> keep(at, anchor.y());
                case WORKSTATION, STORAGE -> {
                    for (var side : Facing.values()) {
                        keep(at.towards(side), anchor.y());
                    }
                }
                default -> {
                }
            }
        }
    }

    /** Keeps the way in from a door free: as far as the use asks, and no further than the first thing that stands in it. */
    private void wayIn(Spot door, Facing in, int y) {
        int deep = use.aisle ? Math.max(grid.width(), grid.depth()) : WAY_IN;
        var spot = door.towards(in);
        for (int step = 0; step < deep && grid.holds(spot.x(), y, spot.z()) && !grid.role(spot.x(), y, spot.z()).solid(); step++) {
            keep(spot, y);
            spot = spot.towards(in);
        }
    }

    private void keep(Spot spot, int y) {
        if (grid.holds(spot.x(), y, spot.z())) {
            kept[grid.index(spot.x(), y, spot.z())] = true;
        }
    }

    private List<Room> rooms() {
        var rooms = new ArrayList<Room>();
        var seen = new boolean[grid.size()];
        for (int y = 1; y < grid.height() - 1; y++) {
            for (int z = 0; z < grid.depth(); z++) {
                for (int x = 0; x < grid.width(); x++) {
                    if (seen[grid.index(x, y, z)] || !floored(x, y, z)) {
                        continue;
                    }
                    var room = new Room(y);
                    var queue = new ArrayDeque<Spot>();
                    seen[grid.index(x, y, z)] = true;
                    queue.add(new Spot(x, z));
                    while (!queue.isEmpty()) {
                        var spot = queue.poll();
                        room.cells.add(spot);
                        for (var side : Facing.values()) {
                            var next = spot.towards(side);
                            if (floored(next.x(), y, next.z()) && !seen[grid.index(next.x(), y, next.z())]) {
                                seen[grid.index(next.x(), y, next.z())] = true;
                                queue.add(next);
                            }
                        }
                    }
                    if (room.cells.size() < SMALLEST_ROOM) {
                        continue;
                    }
                    for (var bed : anchors.stream().filter(anchor -> anchor.kind() == Anchor.Kind.BED).toList()) {
                        if (bed.y() == y && room.cells.contains(new Spot(bed.x(), bed.z()))) {
                            room.beds.add(bed);
                        }
                    }
                    rooms.add(room);
                }
            }
        }
        return rooms;
    }

    /** Whether the cell is a room's floor: indoors, something to stand on under it, a head's room over it. */
    private boolean floored(int x, int y, int z) {
        if (!grid.holds(x, y, z) || !indoors.contains(new Indoors.Cell(x, y, z))
                || !indoors.contains(new Indoors.Cell(x, y + 1, z))) {
            return false;
        }
        var matter = grid.role(x, y, z).matter();
        return matter != Role.Matter.SOLID && matter != Role.Matter.DOOR && GROUNDS.contains(grid.role(x, y - 1, z));
    }
}
