package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.core.building.Facing;
import com.devscafe.citymustgrow.core.defense.Walls;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * What the wall's towers and gatehouses are drawn with: a square shaft of masonry (or of timber on
 * a stone foot, in a hamlet's tier), its storeys as tall as the rampart so that the first deck is
 * level with the wall's walk, a stair that winds up inside along its walls, arrow slits, a battered
 * foot, and a roof that overhangs it on all four sides (or, where it never rains, a flat roof
 * behind a crown of merlons on corbels).
 *
 * <p>Every structure of the wall is drawn with the wall running north to south (along z) through
 * the middle column of its towers, the field to the west and the village to the east. The wall
 * stands {@link Walls#RAMPART} blocks high over the bottom layer and is walked at {@link #WALK}.
 */
final class Towers {

    static final int RAMPART = Walls.RAMPART;
    /** The level one stands at on the wall's walk, and at the doors onto it. */
    static final int WALK = RAMPART + 1;
    /** A storey is as tall as the rampart: the first deck is the walk's level, the doors onto it open from a floor. */
    static final int STOREY = RAMPART;
    /** The side of a shaft, walls included: the smallest has a room of three by three round its stair. */
    static final int MIN_SHAFT = 5;
    static final int MAX_SHAFT = 9;

    private Towers() {
    }

    /** A tower's walls, from corner to corner (both included), the room and its stair inside. */
    record Shaft(int x0, int z0, int x1, int z1) {

        boolean holds(int x, int z) {
            return x >= x0 && x <= x1 && z >= z0 && z <= z1;
        }

        boolean isWall(int x, int z) {
            return holds(x, z) && (x == x0 || x == x1 || z == z0 || z == z1);
        }

        boolean isCorner(int x, int z) {
            return (x == x0 || x == x1) && (z == z0 || z == z1);
        }

        boolean isInside(int x, int z) {
            return holds(x, z) && !isWall(x, z);
        }

        int midX() {
            return (x0 + x1) / 2;
        }

        int midZ() {
            return (z0 + z1) / 2;
        }

        /** The cells inside that are along the walls, in order round the room, clockwise from its north-west corner. */
        List<int[]> ring() {
            var ring = new ArrayList<int[]>();
            int ax = x0 + 1;
            int az = z0 + 1;
            int bx = x1 - 1;
            int bz = z1 - 1;
            for (int x = ax; x < bx; x++) {
                ring.add(new int[] {x, az});
            }
            for (int z = az; z < bz; z++) {
                ring.add(new int[] {bx, z});
            }
            for (int x = bx; x > ax; x--) {
                ring.add(new int[] {x, bz});
            }
            for (int z = bz; z > az; z--) {
                ring.add(new int[] {ax, z});
            }
            return ring;
        }

        /** The cell in the middle of the room, which the stair goes round. */
        int[] core() {
            return new int[] {midX(), midZ()};
        }

        /** The cell just outside the wall at {@code (x, z)}, the way its face looks. */
        static int[] out(int x, int z, Facing facing) {
            return new int[] {x + facing.dx(), z + facing.dz()};
        }

        /** The cells of the face that looks {@code facing}, its corners left out. */
        List<int[]> face(Facing facing) {
            var cells = new ArrayList<int[]>();
            switch (facing) {
                case NORTH -> {
                    for (int x = x0 + 1; x < x1; x++) {
                        cells.add(new int[] {x, z0});
                    }
                }
                case SOUTH -> {
                    for (int x = x0 + 1; x < x1; x++) {
                        cells.add(new int[] {x, z1});
                    }
                }
                case WEST -> {
                    for (int z = z0 + 1; z < z1; z++) {
                        cells.add(new int[] {x0, z});
                    }
                }
                case EAST -> {
                    for (int z = z0 + 1; z < z1; z++) {
                        cells.add(new int[] {x1, z});
                    }
                }
            }
            return cells;
        }

        /** How far along its face a cell is from the face's middle. */
        int fromMiddle(int x, int z, Facing facing) {
            return facing.dx() == 0 ? Math.abs(x - midX()) : Math.abs(z - midZ());
        }
    }

    /** The stair winding up the ring: step {@code s} (its block at level {@code s}) on the ring's cell {@code start + dir·(s - 1)}. */
    record Helix(List<int[]> ring, int start, int dir) {

        int[] at(int step) {
            return ring.get(Math.floorMod(start + dir * (step - 1), ring.size()));
        }

        /** The way up at a step: towards the next one. */
        Facing up(int step) {
            var here = at(step);
            var next = at(step + 1);
            return towards(next[0] - here[0], next[1] - here[1]);
        }
    }

    /** A palette's tier, read off its key. */
    static Palettes.Tier tier(String palette) {
        return palette.endsWith("_brick") ? Palettes.Tier.BRICK
                : palette.endsWith("_stone") ? Palettes.Tier.STONE
                : Palettes.Tier.WOOD;
    }

    /** The largest odd side of shaft that fits in {@code room}, at most {@link #MAX_SHAFT}; less than {@link #MIN_SHAFT} if none. */
    static int shaftSide(int room) {
        int side = Math.min(room, MAX_SHAFT);
        return side % 2 == 1 ? side : side - 1;
    }

    static Facing towards(int dx, int dz) {
        return dx > 0 ? Facing.EAST : dx < 0 ? Facing.WEST : dz > 0 ? Facing.SOUTH : Facing.NORTH;
    }

    /** The level of the top of the walls of a tower whose highest deck is {@code topDeck}. */
    static int wallTop(int topDeck) {
        return topDeck + STOREY - 1;
    }

    /** How far over the top of the walls a hipped roof rises on a shaft: its eaves overhang it by one. */
    static int rise(Shaft shaft) {
        return (Math.min(shaft.x1() - shaft.x0(), shaft.z1() - shaft.z0()) + 2) / 2;
    }

    /**
     * What a wall's cell is made of at level {@code y}. A hamlet's tower is a stone foot as high as
     * the rampart, quoined, then planks between log corners with a log band at each floor; a
     * village's is of masonry all the way, quoined in dressed stone with a dressed string course
     * at each floor (a town's above the foot in brick). A {@code timbered} top storey is framed in
     * the palette's posts and filled with planks, as the old towns crown their stone towers.
     */
    static Role face(Palettes.Tier tier, int y, int topDeck, boolean timbered, boolean corner) {
        boolean top = timbered && y >= topDeck;
        boolean foot = y < RAMPART;
        if (corner) {
            return top || (tier == Palettes.Tier.WOOD && !foot) ? Role.POST : Role.DRESSED;
        }
        if (y % STOREY == 0) {
            return top || tier == Palettes.Tier.WOOD ? Role.BEAM : Role.DRESSED;
        }
        if (top) {
            return Role.GABLE;
        }
        return switch (tier) {
            case WOOD, BRICK -> foot ? Role.MASONRY : Role.WALL;
            case STONE -> Role.MASONRY;
        };
    }

    /** What the wall itself is built of, for the stub that carries its walk to a tower's door. */
    static Role wallStuff(Palettes.Tier tier) {
        return switch (tier) {
            // A hamlet's wall is a palisade: its stub is of logs. A walled town's is cobblestone, a city's stone bricks.
            case WOOD -> Role.POST;
            case STONE -> Role.WALL;
            case BRICK -> Role.MASONRY;
        };
    }

    /** The shaft's footing, walls and empty room, up to the top of its walls. */
    static void shell(Grid grid, Shaft shaft, int topDeck, Palettes.Tier tier, boolean timbered) {
        int top = wallTop(topDeck);
        for (int z = shaft.z0(); z <= shaft.z1(); z++) {
            for (int x = shaft.x0(); x <= shaft.x1(); x++) {
                boolean wall = shaft.isWall(x, z);
                grid.set(x, 0, z, wall ? Role.PLINTH : Role.FLOOR);
                for (int y = 1; y <= top; y++) {
                    grid.set(x, y, z, wall ? face(tier, y, topDeck, timbered, shaft.isCorner(x, z)) : Role.CLEAR);
                }
            }
        }
    }

    /** A stretch of the wall, {@code x} along z from {@code fromZ} to {@code toZ}: a footing and {@link #RAMPART} blocks. */
    static void stub(Grid grid, int x, int fromZ, int toZ, Role stuff) {
        for (int z = fromZ; z <= toZ; z++) {
            grid.set(x, 0, z, Role.PLINTH);
            for (int y = 1; y <= RAMPART; y++) {
                grid.set(x, y, z, stuff);
            }
        }
    }

    /** A door in a wall, its lower half at {@code y}; the anchor faces {@code out}, the way out. */
    static Anchor door(Grid grid, int x, int y, int z, Facing out) {
        grid.set(x, y, z, Role.DOOR_LOWER, out.rotated(2));
        grid.set(x, y + 1, z, Role.DOOR_UPPER, out.rotated(2));
        return new Anchor(Anchor.Kind.ENTRANCE, x, y, z, out);
    }

    /**
     * Arrow slits two high in each storey of each face (on the ground, only in {@code groundFaces}):
     * one in the middle, a pair either side of it on the widest faces. Only through plain wall, and only where they look out onto the air (not
     * into a stretch of wall or a neighbour).
     */
    static void slits(Grid grid, Shaft shaft, int topDeck, List<Facing> groundFaces) {
        for (int deck = 0; deck <= topDeck; deck += STOREY) {
            int low = deck + 2;
            for (var out : deck == 0 ? groundFaces : List.of(Facing.values())) {
                for (var cell : shaft.face(out)) {
                    int along = shaft.fromMiddle(cell[0], cell[1], out);
                    int length = out.dx() == 0 ? shaft.x1() - shaft.x0() + 1 : shaft.z1() - shaft.z0() + 1;
                    boolean placed = length >= MAX_SHAFT ? along == 2 : along == 0;
                    if (!placed) {
                        continue;
                    }
                    var beyond = Shaft.out(cell[0], cell[1], out);
                    boolean clear = true;
                    for (int y = low; y <= low + 1; y++) {
                        clear &= plain(grid.role(cell[0], y, cell[1]))
                                && grid.role(beyond[0], y, beyond[1]).matter() == Role.Matter.OPEN;
                    }
                    if (clear) {
                        grid.set(cell[0], low, cell[1], Role.WINDOW, out);
                        grid.set(cell[0], low + 1, cell[1], Role.WINDOW, out);
                    }
                }
            }
        }
    }

    private static boolean plain(Role role) {
        return role == Role.MASONRY || role == Role.WALL || role == Role.GABLE;
    }

    /**
     * The stair: one of those that wind up the ring from the ground to {@code topDeck} and leave
     * whoever comes in at {@code from} (standing there) able to walk to every one of
     * {@code landings} (cells to stand at: the inside of the doors up the tower). Any of those
     * that work, by the seed; empty if none does.
     */
    static Optional<Helix> helix(Grid grid, Shaft shaft, int topDeck, int[] from, List<int[]> landings,
                                 SimRandom random) {
        var ring = shaft.ring();
        var fits = new ArrayList<Helix>();
        for (int start = 0; start < ring.size(); start++) {
            for (int dir : new int[] {1, -1}) {
                var helix = new Helix(ring, start, dir);
                var tried = grid.copy();
                stairs(tried, shaft, helix, topDeck);
                var targets = new ArrayList<>(landings);
                var last = helix.at(topDeck);
                targets.add(new int[] {last[0], topDeck + 1, last[1]});
                if (reaches(tried, from, targets)) {
                    fits.add(helix);
                }
            }
        }
        return fits.isEmpty() ? Optional.empty() : Optional.of(fits.get(random.nextInt(fits.size())));
    }

    /**
     * Writes the decks and the stair: boards over the whole room at each deck, a step a level up
     * the ring, the boards taken out where they would be over the head of whoever climbs, and the
     * gap under a step too low to stand in filled.
     */
    static void stairs(Grid grid, Shaft shaft, Helix helix, int topDeck) {
        for (int deck = STOREY; deck <= topDeck; deck += STOREY) {
            for (int z = shaft.z0() + 1; z < shaft.z1(); z++) {
                for (int x = shaft.x0() + 1; x < shaft.x1(); x++) {
                    grid.set(x, deck, z, Role.FLOOR);
                }
            }
        }
        for (int step = 1; step <= topDeck; step++) {
            var cell = helix.at(step);
            grid.set(cell[0], step, cell[1], Role.STEP, helix.up(step));
        }
        for (int step = 1; step <= topDeck; step++) {
            var cell = helix.at(step);
            for (int over = step + 1; over <= step + 3; over++) {
                if (grid.role(cell[0], over, cell[1]) == Role.FLOOR) {
                    grid.set(cell[0], over, cell[1], Role.CLEAR);
                }
            }
        }
        for (int z = shaft.z0() + 1; z < shaft.z1(); z++) {
            for (int x = shaft.x0() + 1; x < shaft.x1(); x++) {
                for (int y = 0; y + 2 <= topDeck + 1; y++) {
                    if (grid.role(x, y, z).solid() && grid.role(x, y + 1, z) == Role.CLEAR
                            && grid.role(x, y + 2, z).solid()) {
                        grid.set(x, y + 1, z, Role.FLOOR);
                    }
                }
            }
        }
    }

    /** A torch in the middle of the room on each floor, where it is free; the anchors of those put. */
    static List<Anchor> lights(Grid grid, Shaft shaft, int topDeck) {
        var lights = new ArrayList<Anchor>();
        var core = shaft.core();
        for (int deck = 0; deck <= topDeck; deck += STOREY) {
            int y = deck + 1;
            if (grid.role(core[0], deck, core[1]) == Role.FLOOR && grid.role(core[0], y, core[1]) == Role.CLEAR
                    && grid.role(core[0], y + 1, core[1]) == Role.CLEAR) {
                grid.set(core[0], y, core[1], Role.LIGHT);
                lights.add(new Anchor(Anchor.Kind.LIGHT, core[0], y, core[1], Facing.NORTH));
            }
        }
        return lights;
    }

    /**
     * A battered foot: a stone step against every face, leaning on the wall, where nothing else
     * stands beside it (a door's way out is left by {@code kept}).
     */
    static void batter(Grid grid, Shaft shaft, List<int[]> kept) {
        for (var out : Facing.values()) {
            for (var cell : shaft.face(out)) {
                var beside = Shaft.out(cell[0], cell[1], out);
                boolean free = grid.holds(beside[0], 1, beside[1]) && grid.role(beside[0], 1, beside[1]) == Role.OUTSIDE
                        && kept.stream().noneMatch(k -> k[0] == beside[0] && k[1] == beside[1]);
                if (free) {
                    grid.set(beside[0], 1, beside[1], Role.MASONRY_STAIR, out.rotated(2));
                }
            }
        }
    }

    /**
     * Corbels under the eaves at level {@code y}, jutting from the faces: one at every cell, or at
     * every other one counted from the middle ({@code alternate}), so the roof reads as carried.
     * None over {@code kept} cells (the walk beside a door) nor where something stands already.
     */
    static void brackets(Grid grid, Shaft shaft, int y, boolean alternate, List<int[]> kept, List<Facing> faces) {
        for (var out : faces) {
            for (var cell : shaft.face(out)) {
                var beside = Shaft.out(cell[0], cell[1], out);
                boolean free = grid.holds(beside[0], y, beside[1]) && grid.role(beside[0], y, beside[1]) == Role.OUTSIDE
                        && kept.stream().noneMatch(k -> k[0] == beside[0] && k[1] == beside[1]);
                if (free && (!alternate || shaft.fromMiddle(cell[0], cell[1], out) % 2 == 0)) {
                    grid.set(beside[0], y, beside[1], Role.CORBEL, out.rotated(2));
                }
            }
        }
    }

    /** How a tower ends. */
    enum Top {
        /** A spire whose eaves overhang the walls all round, on corbels. */
        EAVES,
        /** A crown of merlons on corbels round the walls' head, and a spire rising from behind it. */
        CROWNED,
        /** Where it never rains: a flat roof behind a crown of merlons. */
        FLAT
    }

    /** The level of a roof's ring {@code in} cells in from its edge: the edge at {@code base}, then two up a cell in. */
    static int roofLevel(int base, int in) {
        return in == 0 ? base : base + 2 * in;
    }

    /** How high over the walls' top a tower ends, its finial or its corner lanterns included. */
    static int topHeight(Shaft shaft, Top top) {
        return switch (top) {
            case EAVES -> roofLevel(0, rise(shaft)) + 2;
            case CROWNED -> roofLevel(1, rise(shaft) - 1) + 2;
            case FLAT -> 4;
        };
    }

    /** Ends the tower whose walls' top is {@code wallTop}: its roof, its crown, its corbels. */
    static void top(Grid grid, Shaft shaft, int wallTop, Top top, boolean finial, boolean alternate, List<int[]> kept,
                    List<Facing> bracketed) {
        switch (top) {
            case EAVES -> {
                brackets(grid, shaft, wallTop - 1, alternate, kept, bracketed);
                roof(grid, shaft.x0() - 1, shaft.z0() - 1, shaft.x1() + 1, shaft.z1() + 1, wallTop, finial);
            }
            case CROWNED -> {
                // The spire stands on the walls' head, right behind the parapet: the crown is its eaves.
                crown(grid, shaft, wallTop);
                roof(grid, shaft.x0(), shaft.z0(), shaft.x1(), shaft.z1(), wallTop + 1, finial);
            }
            case FLAT -> {
                for (int z = shaft.z0(); z <= shaft.z1(); z++) {
                    for (int x = shaft.x0(); x <= shaft.x1(); x++) {
                        grid.set(x, wallTop + 1, z, Role.RIDGE);
                    }
                }
                crown(grid, shaft, wallTop + 1);
            }
        }
    }

    /**
     * A steep hipped roof over the cells from {@code (ax0, az0)} to {@code (ax1, az1)}, a spire: its
     * edge at {@code base}, then two levels up for each cell in, every step on two whole blocks of
     * the roof's wood (which carry it on the ring below and shut the room), to a ridge beam, or to
     * a point over a square. What is under it is kept clear. A {@code finial} is a post with a
     * lantern on the point (or the middle of the ridge).
     */
    static void roof(Grid grid, int ax0, int az0, int ax1, int az1, int base, boolean finial) {
        int top = Math.min(ax1 - ax0, az1 - az0) / 2;
        boolean square = ax1 - ax0 == az1 - az0;
        for (int z = az0; z <= az1; z++) {
            for (int x = ax0; x <= ax1; x++) {
                int west = x - ax0;
                int east = ax1 - x;
                int north = z - az0;
                int south = az1 - z;
                int in = Math.min(Math.min(west, east), Math.min(north, south));
                int y = roofLevel(base, in);
                for (int under = base; under < y && in > 0; under++) {
                    if (under >= y - 2 && !grid.role(x, under, z).solid()) {
                        grid.set(x, under, z, Role.SHINGLE);
                    } else if (under < y - 2 && under > base) {
                        grid.set(x, under, z, Role.CLEAR);
                    }
                }
                if (in == top && square) {
                    // The point: its two blocks stand one over the last ring, and the finial on them.
                    grid.set(x, y, z, finial ? Role.RAIL : Role.OUTSIDE);
                    if (finial) {
                        grid.set(x, y + 1, z, Role.LANTERN);
                    }
                } else if (in == top) {
                    grid.set(x, y, z, Role.RIDGE);
                } else {
                    var up = in == west ? Facing.EAST : in == east ? Facing.WEST : in == north ? Facing.SOUTH : Facing.NORTH;
                    grid.set(x, y, z, Role.ROOF, up);
                }
            }
        }
        if (finial && !square) {
            int ridge = roofLevel(base, top);
            grid.set((ax0 + ax1) / 2, ridge + 1, (az0 + az1) / 2, Role.RAIL);
            grid.set((ax0 + ax1) / 2, ridge + 2, (az0 + az1) / 2, Role.LANTERN);
        }
    }

    /**
     * A crown round the shaft's head: corbels a cell out from the walls at {@code level}, a course of
     * masonry on them and merlons over it, at the corners and every other cell with a crenel
     * between; a lantern on each corner merlon.
     */
    static void crown(Grid grid, Shaft shaft, int level) {
        for (int z = shaft.z0() - 1; z <= shaft.z1() + 1; z++) {
            for (int x = shaft.x0() - 1; x <= shaft.x1() + 1; x++) {
                if (shaft.holds(x, z)) {
                    continue;
                }
                boolean westOrEast = x < shaft.x0() || x > shaft.x1();
                boolean corner = westOrEast && (z < shaft.z0() || z > shaft.z1());
                var back = x < shaft.x0() ? Facing.EAST : x > shaft.x1() ? Facing.WEST
                        : z < shaft.z0() ? Facing.SOUTH : Facing.NORTH;
                grid.set(x, level, z, Role.CORBEL, back);
                grid.set(x, level + 1, z, Role.MASONRY);
                int along = westOrEast && !corner ? Math.abs(z - shaft.midZ()) : Math.abs(x - shaft.midX());
                if (corner || along % 2 == 1) {
                    grid.set(x, level + 2, z, Role.MASONRY);
                }
                if (corner) {
                    grid.set(x, level + 3, z, Role.LANTERN);
                }
            }
        }
    }

    /** A lamp post: two wall-posts with a lantern on them. */
    static void lamp(Grid grid, int x, int z) {
        grid.set(x, 1, z, Role.PARAPET);
        grid.set(x, 2, z, Role.PARAPET);
        grid.set(x, 3, z, Role.LANTERN);
    }

    /** The land beside the shaft, a cell all round, made up where it falls short. */
    static void ground(Grid grid, Shaft shaft) {
        for (int z = shaft.z0() - 1; z <= shaft.z1() + 1; z++) {
            for (int x = shaft.x0() - 1; x <= shaft.x1() + 1; x++) {
                if (grid.holds(x, 0, z) && grid.role(x, 0, z) == Role.OUTSIDE) {
                    grid.set(x, 0, z, Role.GROUND);
                }
            }
        }
    }

    /**
     * Whether, standing at {@code from}, one walks to every one of {@code targets}: a step up or a
     * step down at a time (never a drop, inside a tower), doors opened, within the grid.
     */
    static boolean reaches(Grid grid, int[] from, List<int[]> targets) {
        if (!stands(grid, from[0], from[1], from[2])) {
            return false;
        }
        var reached = new boolean[grid.size()];
        var queue = new ArrayDeque<int[]>();
        reached[grid.index(from[0], from[1], from[2])] = true;
        queue.add(from);
        while (!queue.isEmpty()) {
            var cell = queue.poll();
            for (var side : Facing.values()) {
                int x = cell[0] + side.dx();
                int z = cell[2] + side.dz();
                for (int y = cell[1] - 1; y <= cell[1] + 1; y++) {
                    if (!grid.holds(x, y, z) || reached[grid.index(x, y, z)] || !stands(grid, x, y, z)) {
                        continue;
                    }
                    // Up, the head clears the cell over where one stood; down, the one over where one lands.
                    boolean clear = y > cell[1] ? open(grid, cell[0], cell[1] + 2, cell[2])
                            : y < cell[1] ? open(grid, x, y + 2, z) : true;
                    if (clear) {
                        reached[grid.index(x, y, z)] = true;
                        queue.add(new int[] {x, y, z});
                    }
                }
            }
        }
        return targets.stream().allMatch(target -> grid.holds(target[0], target[1], target[2])
                && reached[grid.index(target[0], target[1], target[2])]);
    }

    private static boolean stands(Grid grid, int x, int y, int z) {
        return y >= 1 && grid.holds(x, y + 1, z) && grid.role(x, y - 1, z).solid() && open(grid, x, y, z)
                && open(grid, x, y + 1, z);
    }

    private static boolean open(Grid grid, int x, int y, int z) {
        if (!grid.holds(x, y, z)) {
            return false;
        }
        var matter = grid.role(x, y, z).matter();
        return matter == Role.Matter.OPEN || matter == Role.Matter.DOOR;
    }
}
