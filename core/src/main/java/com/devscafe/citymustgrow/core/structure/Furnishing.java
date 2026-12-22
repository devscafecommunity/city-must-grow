package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.core.building.Facing;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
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
        /** A common room with a hearth and a kitchen corner, guest rooms above. */
        TAVERN
    }

    /** The share of the floor that stays free to walk on, whatever the room could still take. */
    public static final double ROOM_TO_WALK = 0.55;
    /** A stretch of floor smaller than this is a landing or a cupboard, not a room. */
    static final int SMALLEST_ROOM = 4;

    /** The roles this pass puts, the hearth's oven and the work table included: what {@link Measures} counts as furnishings. */
    static final Set<Role> PIECES = EnumSet.of(Role.TABLE, Role.SEAT, Role.CHEST, Role.CARPET, Role.HEARTH, Role.BOOKSHELF,
            Role.FURNACE, Role.CRAFTING_TABLE);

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
    private final Grid grid;
    private final Set<Indoors.Cell> indoors;
    private final boolean[] kept;
    private final SimRandom random;
    private final int wealth;
    private final int floor;
    private int walked;

    private Furnishing(StructurePlan plan, SimRandom random) {
        this.plan = plan;
        this.grid = plan.grid().copy();
        this.indoors = Indoors.of(plan);
        this.kept = new boolean[grid.size()];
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
        var rooms = pass.rooms();
        if (rooms.isEmpty()) {
            return plan;
        }
        int ground = rooms.stream().mapToInt(room -> room.y).min().orElse(1);
        for (var room : rooms) {
            pass.room(room, use, room.y == ground);
        }
        var furnished = plan.with(pass.grid);
        return VoxelValidator.check(furnished, List.of(AgentProfile.VILLAGER, AgentProfile.PLAYER)).isEmpty() ? furnished : plan;
    }

    /** The rooms of a plan, from the ground up: what the pass furnishes, for those who measure it. */
    static List<Room> rooms(StructurePlan plan) {
        return new Furnishing(plan, SimRandom.seeded(0)).rooms();
    }

    // ---------------------------------------------------------------- the rooms

    private void room(Room room, Use use, boolean ground) {
        boolean living = ground || room.beds.isEmpty();
        if (living && !hearth(room)) {
            // No chimney to lay a fire under (a flat roof): a closed oven against a wall.
            oven(room);
        }
        for (var bed : room.beds) {
            bedside(room, bed);
        }
        if (living) {
            table(room, wealth >= 1 && room.cells.size() >= 20, wealth >= 1);
            stores(room, use == Use.TAVERN ? 3 : 1 + wealth);
            if (use == Use.TAVERN) {
                table(room, false, true);
            }
            if (wealth >= 1) {
                shelves(room, wealth);
            }
            rug(room, 2 + Math.min(wealth, 1), 2 + wealth / 2, centre(room));
        } else {
            if (wealth >= 2) {
                // A writing table by the wall.
                table(room, false, false);
            }
            if (wealth >= 1) {
                shelves(room, 1);
            }
            // A rug to step out of bed onto, in the middle of the bedroom.
            rug(room, 2 + Math.min(wealth, 1), 2 + wealth / 2, centre(room));
        }
    }

    /** The hearth: logs laid on the floor before the chimney, and in a richer house an oven beside it. */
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
                for (var side : List.of(wall.rotated(1), wall.rotated(3))) {
                    var beside = spot.towards(side);
                    if (wealth >= 1 && against(room, beside, wall)
                            && place(room, List.of(new Piece(beside, Role.FURNACE, into)))) {
                        keep(beside.towards(into), room.y);
                        break;
                    }
                }
                return true;
            }
        }
        return false;
    }

    private boolean oven(Room room) {
        for (var spot : shuffled(wallSpots(room))) {
            var into = spot.wall().rotated(2);
            if (place(room, List.of(new Piece(spot.at(), Role.FURNACE, into)))) {
                keep(spot.at().towards(into), room.y);
                return true;
            }
        }
        return false;
    }

    /**
     * A table against a wall with a seat at each end ({@code longer}: two boards; {@code facing}:
     * a third seat before it); with one seat where the wall has no room for two.
     */
    private boolean table(Room room, boolean longer, boolean facing) {
        var spots = shuffled(wallSpots(room));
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
                return true;
            }
        }
        if (longer) {
            return table(room, false, facing);
        }
        for (var spot : spots) {
            for (var along : List.of(spot.wall().rotated(1), spot.wall().rotated(3))) {
                if (place(room, List.of(new Piece(spot.at(), Role.TABLE, spot.wall().rotated(2)),
                        new Piece(spot.at().towards(along), Role.SEAT, along)))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The stores: a chest in a corner and the work table beside it, and as many chests more along the wall as {@code chests} says. */
    private boolean stores(Room room, int chests) {
        var spots = new ArrayList<>(shuffled(wallSpots(room)));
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
                var next = bench;
                for (int more = 1; more < chests; more++) {
                    next = next.towards(along);
                    if (!against(room, next, spot.wall()) || !place(room, List.of(new Piece(next, Role.CHEST, into)))) {
                        break;
                    }
                    keep(next.towards(into), room.y);
                }
                return true;
            }
        }
        return false;
    }

    /** Book cases side by side against a wall. */
    private boolean shelves(Room room, int cases) {
        for (var spot : shuffled(wallSpots(room))) {
            if (!place(room, List.of(new Piece(spot.at(), Role.BOOKSHELF, spot.wall().rotated(2))))) {
                continue;
            }
            var along = spot.wall().rotated(1);
            var next = spot.at();
            for (int more = 1; more < cases; more++) {
                next = next.towards(along);
                if (!against(room, next, spot.wall())
                        || !place(room, List.of(new Piece(next, Role.BOOKSHELF, spot.wall().rotated(2))))) {
                    break;
                }
            }
            return true;
        }
        return false;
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
                        grid.set(best[0] + dx, room.y, best[1] + dz, Role.CARPET);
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
                            keep(new Spot(x, z).towards(side), y);
                            keep(new Spot(x, z).towards(side), y + 1);
                        }
                    }
                }
            }
        }
        for (var anchor : plan.anchors()) {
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
                    for (var bed : plan.anchors(Anchor.Kind.BED)) {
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
        return GROUNDS.contains(grid.role(x, y - 1, z));
    }
}
