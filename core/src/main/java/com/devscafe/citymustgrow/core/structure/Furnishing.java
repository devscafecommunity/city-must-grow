package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.core.building.Facing;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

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
        HOUSE,
        /** A common room with a hearth and a kitchen behind the bar, guest rooms off a corridor above. */
        TAVERN,
        /** A council table with its seats, the archive's cases and chests along the walls. */
        HALL,
        /** A tally table by the stacks, shelves over a chest. */
        STOREHOUSE,
        /** A mess table, a chest at the foot of each bunk, racks on the walls. */
        GARRISON,
        /** A runner up the aisle between the pews; nothing else is the congregation's to move. */
        CHURCH
    }

    /** The share of the floor that stays free to walk on, whatever the room could still take. */
    public static final double ROOM_TO_WALK = 0.55;
    /** A stretch of floor smaller than this is a landing or a cupboard, not a room. */
    static final int SMALLEST_ROOM = 4;

    /** The roles this pass puts, the hearth's oven and the work table included: what {@link Measures} counts as furnishings. */
    static final Set<Role> PIECES = EnumSet.of(Role.TABLE, Role.SEAT, Role.CHEST, Role.CARPET, Role.CARPET_B, Role.CARPET_C,
            Role.HEARTH, Role.HOOD, Role.BOOKSHELF, Role.FURNACE, Role.CRAFTING_TABLE, Role.SHELF, Role.POT, Role.LANTERN,
            Role.LAMP);
    /** What the pass divides a storey with, and the light it gives a room it has shut off. */
    static final Set<Role> DIVIDERS = EnumSet.of(Role.PARTITION, Role.INNER_DOOR_LOWER, Role.INNER_DOOR_UPPER, Role.LIGHT);
    /** A room cut off from a storey keeps at least this much floor, and so does what is left. */
    static final int SMALLEST_CUT = 6;
    private static final List<Role> RUGS = List.of(Role.CARPET, Role.CARPET_B, Role.CARPET_C);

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
    private final List<Anchor> anchors;
    /** The cells round a stair's foot and head: the room they are in is the one the others open onto. */
    private final boolean[] landing;
    private Grid grid;
    private final Set<Indoors.Cell> indoors;
    private final boolean[] kept;
    private final SimRandom random;
    private final int wealth;
    private final int floor;
    private int walked;
    /** The rug of the room being furnished: one of the palette's three. */
    private Role rug = Role.CARPET;

    private Furnishing(StructurePlan plan, SimRandom random) {
        this.plan = plan;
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
        var pass = new Furnishing(plan, random);
        if (pass.rooms().isEmpty()) {
            return plan;
        }
        if (use == Use.HOUSE || use == Use.TAVERN) {
            pass.divide(use);
        }
        var rooms = pass.rooms();
        int ground = rooms.stream().mapToInt(room -> room.y).min().orElse(1);
        var largest = rooms.stream().max(Comparator.comparingInt(room -> room.cells.size())).orElseThrow();
        for (var room : rooms) {
            pass.rug = RUGS.get(room == rooms.getFirst() ? 0 : random.nextInt(RUGS.size()));
            switch (use) {
                case HOUSE, TAVERN -> pass.room(room, use, room.y == ground);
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
        return new Furnishing(plan, SimRandom.seeded(0)).rooms();
    }

    // ---------------------------------------------------------------- the rooms

    private void room(Room room, Use use, boolean ground) {
        boolean living = ground || (room.beds.isEmpty() && !corridor(room) && use == Use.HOUSE);
        boolean fireplace = living && hearth(room);
        if (living && !fireplace) {
            // No chimney to lay a fire under (a flat roof): a closed oven against a wall, under a hood.
            oven(room);
        }
        for (var bed : room.beds) {
            bedside(room, bed);
        }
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
            runner(room);
        } else {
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
        for (var bed : room.beds) {
            bedside(room, bed);
        }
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
        for (var bed : room.beds) {
            bedside(room, bed);
        }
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
            runner(room);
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

    /** A runner: the longest straight strip of bare floor in the room, one wide, laid as a rug. */
    private boolean runner(Room room) {
        List<Spot> best = List.of();
        var middle = centre(room);
        for (var start : room.cells) {
            for (var along : List.of(Facing.EAST, Facing.SOUTH)) {
                if (bare(room, start.towards(along.rotated(2)), 1, 1)) {
                    continue;
                }
                var strip = new ArrayList<Spot>();
                for (var spot = start; bare(room, spot, 1, 1); spot = spot.towards(along)) {
                    strip.add(spot);
                }
                // The strip nearest the room's middle among the longest.
                if (strip.size() > best.size() || (strip.size() == best.size() && !strip.isEmpty()
                        && strip.get(strip.size() / 2).distanceTo(middle) < best.get(best.size() / 2).distanceTo(middle))) {
                    best = strip;
                }
            }
        }
        if (best.size() < 3) {
            return false;
        }
        // Not to the very walls: a cell of floor shows at each end.
        for (var spot : best.subList(1, best.size() - 1)) {
            grid.set(spot.x(), room.y, spot.z(), rug);
        }
        return true;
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
            if (grid.role(spot.x(), y, spot.z()) == Role.CLEAR && grid.role(spot.x(), y + 1, spot.z()) == Role.FLOOR
                    && grid.role(spot.x(), room.y, spot.z()).matter() == Role.Matter.OPEN) {
                grid.set(spot.x(), y, spot.z(), Role.LAMP);
                return;
            }
        }
    }

    /** A pot of flowers on the table at the spot where a window is over it; else a lantern, in a house that can afford the oil. */
    private void light(Room room, Spot table) {
        int y = room.y + 1;
        if (grid.role(table.x(), room.y, table.z()) != Role.TABLE || grid.role(table.x(), y, table.z()) != Role.CLEAR
                || !indoors.contains(new Indoors.Cell(table.x(), y, table.z()))) {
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
    private void divide(Use use) {
        var before = grid.copy();
        var places = new ArrayList<>(anchors);
        int ground = rooms().stream().mapToInt(room -> room.y).min().orElse(1);
        boolean cut = true;
        for (int round = 0; cut && round < 6; round++) {
            cut = false;
            for (var room : rooms()) {
                if (room.y > ground && cut(room, use)) {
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

    private boolean cut(Room room, Use use) {
        int want = use == Use.TAVERN ? 1 : 2;
        if (room.beds.size() <= (use == Use.TAVERN ? 0 : 2)) {
            return false;
        }
        Spot home = null;
        for (var spot : room.cells) {
            if (landing[grid.index(spot.x(), room.y, spot.z())]) {
                home = spot;
                break;
            }
        }
        if (home == null) {
            return false;
        }
        List<Spot> bestRun = null;
        Spot bestDoor = null;
        Facing bestAcross = null;
        Set<Spot> bestNear = null;
        int bestScore = Integer.MAX_VALUE;
        for (var start : room.cells) {
            for (var along : List.of(Facing.EAST, Facing.SOUTH)) {
                var behind = start.towards(along.rotated(2));
                if (room.cells.contains(behind) || !grid.role(behind.x(), room.y, behind.z()).solid()) {
                    continue;
                }
                var run = new ArrayList<Spot>();
                var end = start;
                while (wallable(room, end)) {
                    run.add(end);
                    end = end.towards(along);
                }
                if (run.size() < 2 || room.cells.contains(end) || !grid.role(end.x(), room.y, end.z()).solid()) {
                    continue;
                }
                var near = reach(room, home, run);
                var far = new LinkedHashSet<>(room.cells);
                far.removeAll(run);
                far.removeAll(near);
                if (near.size() < SMALLEST_CUT || far.size() < SMALLEST_CUT || !reach(room, far.iterator().next(), run).equals(far)) {
                    continue;
                }
                int bedsFar = (int) room.beds.stream().filter(bed -> far.contains(new Spot(bed.x(), bed.z()))).count();
                int bedsNear = room.beds.size() - bedsFar;
                if (bedsFar == 0 || (use == Use.HOUSE && bedsNear == 0)) {
                    continue;
                }
                var across = along.rotated(1);
                Spot door = null;
                for (var spot : run) {
                    var one = spot.towards(across);
                    var other = spot.towards(across.rotated(2));
                    if (bare(room, one, 1, 1) && bare(room, other, 1, 1)
                            && (door == null || spot.distanceTo(home) < door.distanceTo(home))) {
                        door = spot;
                    }
                }
                if (door == null) {
                    continue;
                }
                int score = 20 * Math.abs(bedsFar - want) + (use == Use.HOUSE ? Math.abs(near.size() - far.size()) : far.size());
                if (score < bestScore) {
                    bestScore = score;
                    bestRun = run;
                    bestDoor = door;
                    bestAcross = across;
                    bestNear = near;
                }
            }
        }
        if (bestRun == null) {
            return false;
        }
        for (var spot : bestRun) {
            for (int y = room.y; grid.role(spot.x(), y, spot.z()) == Role.CLEAR
                    && indoors.contains(new Indoors.Cell(spot.x(), y, spot.z())); y++) {
                grid.set(spot.x(), y, spot.z(), Role.PARTITION);
            }
        }
        grid.set(bestDoor.x(), room.y, bestDoor.z(), Role.INNER_DOOR_LOWER, bestAcross);
        grid.set(bestDoor.x(), room.y + 1, bestDoor.z(), Role.INNER_DOOR_UPPER, bestAcross);
        keep(bestDoor.towards(bestAcross), room.y);
        keep(bestDoor.towards(bestAcross.rotated(2)), room.y);
        var far = new LinkedHashSet<>(room.cells);
        far.removeAll(bestRun);
        far.removeAll(bestNear);
        lit(room, bestNear);
        lit(room, far);
        return true;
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
                if (grid.role(spot.x(), hood, spot.z()) == Role.CLEAR && grid.role(stack.x(), hood, stack.z()) == Role.CHIMNEY
                        && indoors.contains(new Indoors.Cell(spot.x(), hood, spot.z()))) {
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
            if (grid.role(spot.at().x(), room.y + 1, spot.at().z()) == Role.CLEAR
                    && indoors.contains(new Indoors.Cell(spot.at().x(), room.y + 1, spot.at().z()))) {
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
        if (grid.role(under.x(), y, under.z()) == Role.CLEAR && indoors.contains(new Indoors.Cell(under.x(), y, under.z()))
                && grid.role(beyond.x(), y, beyond.z()).solid() && !windowed(under, y)) {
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
        if (grid.role(spot.x(), y, spot.z()) == Role.CLEAR && !windowed(spot, y)
                && indoors.contains(new Indoors.Cell(spot.x(), y, spot.z()))) {
            grid.set(spot.x(), y, spot.z(), Role.BOOKSHELF);
        }
    }

    /** A chest at the foot of the bed; a table at its head where the foot has no room, and in a richer house as well. */
    private void bedside(Room room, Anchor bed) {
        var foot = new Spot(bed.x(), bed.z());
        var away = bed.facing().rotated(2);
        boolean chest = place(room, List.of(new Piece(foot.towards(away), Role.CHEST, away)));
        if (chest && wealth == 0) {
            return;
        }
        var head = foot.towards(bed.facing());
        for (var side : List.of(bed.facing().rotated(1), bed.facing().rotated(3))) {
            if (place(room, List.of(new Piece(head.towards(side), Role.TABLE, away)))) {
                if (wealth >= 2) {
                    light(room, head.towards(side));
                }
                return;
            }
        }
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

    private boolean bedsReached(Room room) {
        for (var bed : room.beds) {
            var foot = new Spot(bed.x(), bed.z());
            boolean beside = false;
            for (var cell : List.of(foot, foot.towards(bed.facing()))) {
                for (var side : Facing.values()) {
                    beside |= walkable(room, cell.towards(side));
                }
            }
            if (!beside) {
                return false;
            }
        }
        return true;
    }

    /** Whether the cell is the room's and a wall stands beside it on the {@code wall} side. */
    private boolean against(Room room, Spot spot, Facing wall) {
        var beyond = spot.towards(wall);
        return room.cells.contains(spot) && !room.cells.contains(beyond) && grid.role(beyond.x(), room.y, beyond.z()).solid();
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
     * The cells nothing may stand on: beside every door (two deep inside the way in), round the
     * foot and the head of every stair, where one stands to work, and beside what is worked at or
     * opened.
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
                case ENTRANCE -> {
                    var in = anchor.facing().rotated(2);
                    keep(at.towards(in), anchor.y());
                    keep(at.towards(in).towards(in), anchor.y());
                }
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
