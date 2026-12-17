package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.core.building.Facing;
import java.util.ArrayList;
import java.util.List;

/**
 * The volumes a large building is put together from, and the one way they are joined into cells.
 *
 * <p>A {@link Volume} is a box of walls on a footprint, maybe wider above a jetty, under a roof of
 * its own that overhangs it. Its <em>envelope</em> is every cell under its roof and within its
 * walls: the walls themselves and the room they shut in. Volumes that join (a hall, the wing that
 * brings its door forward, a dormer) share their rooms: where one's wall falls in another's room
 * it gives way, and where one's roof falls in another's envelope it is not laid, so two roofs meet
 * in a valley as builders make them. A volume that stands apart ({@code apart}: a tower, a curtain
 * wall, a gatehouse) keeps all of its envelope to itself, over whatever was drawn there before.
 *
 * <p>Whatever of a room then still touches the open air (a step of a steep spire, the side of a
 * passage cut through a gatehouse) is closed with the volume's own skin, so a building drawn this
 * way never leaks however its volumes overlap.
 */
final class HallMassing {

    private HallMassing() {
    }

    /** A rectangle of the ground, its edges included. */
    record Rect(int x0, int z0, int x1, int z1) {

        Rect {
            if (x1 < x0 || z1 < z0) {
                throw new IllegalArgumentException("not a rectangle: " + x0 + "," + z0 + " to " + x1 + "," + z1);
            }
        }

        /** {@code width} cells wide, centred in a row of {@code across} (one to the west where it cannot be exactly). */
        static Rect centred(int across, int width, int z0, int depth) {
            int x0 = (across - width) / 2;
            return new Rect(x0, z0, x0 + width - 1, z0 + depth - 1);
        }

        int width() {
            return x1 - x0 + 1;
        }

        int depth() {
            return z1 - z0 + 1;
        }

        boolean contains(int x, int z) {
            return x >= x0 && x <= x1 && z >= z0 && z <= z1;
        }

        /** Strictly inside: in it and not on its edge. */
        boolean within(int x, int z) {
            return x > x0 && x < x1 && z > z0 && z < z1;
        }

        boolean onEdge(int x, int z) {
            return contains(x, z) && !within(x, z);
        }

        boolean isCorner(int x, int z) {
            return (x == x0 || x == x1) && (z == z0 || z == z1);
        }

        Rect grown(int by) {
            return grown(by, by, by, by);
        }

        Rect grown(int west, int north, int east, int south) {
            return new Rect(x0 - west, z0 - north, x1 + east, z1 + south);
        }

        /** The way out of the rectangle from a cell of its edge (north or south at the corners). */
        Facing outward(int x, int z) {
            return z == z0 ? Facing.NORTH : z == z1 ? Facing.SOUTH : x == x0 ? Facing.WEST : Facing.EAST;
        }

        /** The cells of its edge, going round it clockwise from the north-west corner. */
        List<int[]> ring() {
            var cells = new ArrayList<int[]>();
            for (int x = x0; x < x1; x++) {
                cells.add(new int[] {x, z0});
            }
            for (int z = z0; z < z1; z++) {
                cells.add(new int[] {x1, z});
            }
            for (int x = x1; x > x0; x--) {
                cells.add(new int[] {x, z1});
            }
            for (int z = z1; z > z0; z--) {
                cells.add(new int[] {x0, z});
            }
            if (cells.isEmpty()) {
                cells.add(new int[] {x0, z0});
            }
            return cells;
        }

        /** How far the cell is along its side of the edge, from the corner that side starts at. */
        int along(int x, int z) {
            return z == z0 || z == z1 ? x - x0 : z - z0;
        }

        /** How many cells the side of the edge the cell is on has. */
        int side(int x, int z) {
            return z == z0 || z == z1 ? width() : depth();
        }
    }

    /** The shape of a volume's roof. */
    enum Roof {
        /** Two slopes, the ridge running along x. */
        GABLE_X,
        /** Two slopes, the ridge running along z. */
        GABLE_Z,
        /** Slopes on all four sides: a ridge on an oblong, a spire on a square. */
        HIP,
        /** Level, on the walls: a deck behind a parapet. */
        FLAT
    }

    /** How a volume's walls are dressed. */
    enum Skin {
        /** Wall between posts on a course of stone, under a plate: the houses' way. */
        TIMBER,
        /** Masonry up to its band, a frame of timber filled with planks above. */
        MANOR,
        /** Masonry throughout, dressed stone at its corners, its foot and its bands. */
        STONE
    }

    /**
     * A box of walls under a roof. Its walls stand on {@code base} up to the {@code plate} (a band
     * between storeys; 0 for none) and on {@code upper} above it: an upper rectangle larger than the
     * base is a jetty, the upper floor out over the lower. Its walls end at {@code top}; the roof
     * overhangs {@code upper} by {@code overhang} and rises one level per cell at the eaves and
     * {@code rise} per cell above them (two make a steep spire).
     */
    record Volume(Rect base, Rect upper, int plate, int top, Roof roof, int rise, int overhang, Skin skin, boolean apart) {

        Volume {
            if (plate == 0 && !upper.equals(base)) {
                throw new IllegalArgumentException("a jetty needs a band to stand on");
            }
            if (upper.x0() > base.x0() || upper.z0() > base.z0() || upper.x1() < base.x1() || upper.z1() < base.z1()) {
                throw new IllegalArgumentException("the upper walls stand over the lower ones or beyond them");
            }
        }

        /** A box with neither a band nor a jetty. */
        static Volume plain(Rect rect, int top, Roof roof, int rise, int overhang, Skin skin, boolean apart) {
            return new Volume(rect, rect, 0, top, roof, rise, overhang, skin, apart);
        }

        Rect rectAt(int y) {
            return plate > 0 && y >= plate ? upper : base;
        }

        /** What the roof covers: the upper walls and its overhang (a flat roof does not overhang). */
        Rect roofRect() {
            return roof == Roof.FLAT ? upper : upper.grown(overhang);
        }

        /** How many cells in from the roof's edge the cell is, across the slope it is on. */
        private int across(int x, int z) {
            var f = roofRect();
            int dx = Math.min(x - f.x0(), f.x1() - x);
            int dz = Math.min(z - f.z0(), f.z1() - z);
            return switch (roof) {
                case GABLE_X -> dz;
                case GABLE_Z -> dx;
                case HIP, FLAT -> Math.min(dx, dz);
            };
        }

        /** The most cells in from the edge any cell of the roof is. */
        private int most() {
            var f = roofRect();
            return switch (roof) {
                case GABLE_X -> (f.depth() - 1) / 2;
                case GABLE_Z -> (f.width() - 1) / 2;
                case HIP, FLAT -> (Math.min(f.width(), f.depth()) - 1) / 2;
            };
        }

        private int count() {
            var f = roofRect();
            return switch (roof) {
                case GABLE_X -> f.depth();
                case GABLE_Z -> f.width();
                case HIP, FLAT -> Math.min(f.width(), f.depth());
            };
        }

        /** Whether the cell is on the ridge (or the very top of a spire): a slope of an odd count of cells has one. */
        boolean isRidge(int x, int z) {
            return roof != Roof.FLAT && roofRect().contains(x, z) && count() % 2 == 1 && across(x, z) == most();
        }

        /** The level of the roof over the cell; below the land where the roof does not cover it. */
        int surface(int x, int z) {
            if (!roofRect().contains(x, z)) {
                return Integer.MIN_VALUE;
            }
            if (roof == Roof.FLAT) {
                return top + 1;
            }
            // The ridge lies level with the steps beside it (one higher on a steep roof), as a beam along their tops.
            return isRidge(x, z) ? rising(most() - 1) + rise - 1 : rising(across(x, z));
        }

        private int rising(int in) {
            int over = in - overhang;
            return top + 1 + (over <= 0 ? over : rise * over);
        }

        /** The highest level of the roof. */
        int peak() {
            var f = roofRect();
            int highest = Integer.MIN_VALUE;
            for (int z = f.z0(); z <= f.z1(); z++) {
                for (int x = f.x0(); x <= f.x1(); x++) {
                    highest = Math.max(highest, surface(x, z));
                }
            }
            return highest;
        }

        /** The way up the roof's slope at the cell, towards the ridge. */
        Facing up(int x, int z) {
            var f = roofRect();
            int dx = Math.min(x - f.x0(), f.x1() - x);
            int dz = Math.min(z - f.z0(), f.z1() - z);
            boolean alongZ = roof == Roof.GABLE_X || (roof != Roof.GABLE_Z && dz <= dx);
            if (alongZ) {
                return z - f.z0() < f.z1() - z ? Facing.SOUTH : Facing.NORTH;
            }
            return x - f.x0() < f.x1() - x ? Facing.EAST : Facing.WEST;
        }

        /** Whether the cell is in the envelope: within the walls of its level and under the roof. */
        boolean holds(int x, int y, int z) {
            return y >= 1 && y < surface(x, z) && rectAt(y).contains(x, z);
        }

        /** Whether the cell is in the room: in the envelope and off the walls (and off the band). */
        boolean inside(int x, int y, int z) {
            var rect = plate > 0 && y == plate ? base : rectAt(y);
            return holds(x, y, z) && rect.within(x, z);
        }

        /** Whether a level is of stone: all of a stone volume, a manor's below its band. */
        boolean stoneAt(int y) {
            return skin == Skin.STONE || (skin == Skin.MANOR && y < plate);
        }

        /** What the wall is made of at a cell of the envelope off the room. */
        Role shell(int x, int y, int z) {
            if (y > top) {
                return skin == Skin.STONE ? Role.MASONRY : Role.GABLE;
            }
            if (plate > 0 && y == plate) {
                return skin == Skin.STONE ? Role.DRESSED : Role.BEAM;
            }
            var rect = rectAt(y);
            boolean corner = rect.isCorner(x, z);
            if (stoneAt(y)) {
                return corner || y == 1 ? Role.DRESSED : Role.MASONRY;
            }
            if (corner) {
                return Role.POST;
            }
            if (y == top) {
                return Role.BEAM;
            }
            if (skin == Skin.TIMBER) {
                return y == 1 ? Role.BASE : Role.WALL;
            }
            // A manor's upper floor is framed: a stud every third cell, planks between.
            return rect.along(x, z) % 3 == 0 ? Role.POST : Role.GABLE;
        }

        /** What closes a room where it would touch the open air: the wall's stuff, or the roof's above the walls. */
        Role skinAt(int y) {
            if (y > top) {
                return Role.SHINGLE;
            }
            return stoneAt(y) ? Role.MASONRY : skin == Skin.TIMBER ? Role.WALL : Role.GABLE;
        }

        /** The roof's cell over a column: a deck of a flat roof (its rim the wall's), a ridge or a step up. */
        Role roofRole(int x, int z) {
            if (roof == Roof.FLAT) {
                if (upper.onEdge(x, z)) {
                    return stoneAt(top) ? Role.MASONRY : shell(x, top, z);
                }
                return stoneAt(top) ? Role.MASONRY_SLAB : Role.RIDGE;
            }
            return isRidge(x, z) ? Role.RIDGE : Role.ROOF;
        }
    }

    /**
     * Volumes being joined into a grid. Add the joining volumes first and those standing apart after
     * (the later of those wins where they overlap), {@link #carve} the open ways through them, then
     * {@link #draw}; the dressing goes on the grid afterwards, asking {@link #air} where it may.
     */
    static final class Composition {

        private final int width;
        private final int depth;
        private final int height;
        private final List<Volume> volumes = new ArrayList<>();
        private final boolean[] carved;
        private final int[] owner;
        private final boolean[] room;
        private final Grid grid;

        Composition(int width, int depth, int height) {
            this.width = width;
            this.depth = depth;
            this.height = height;
            this.grid = new Grid(width, height, depth);
            this.carved = new boolean[grid.size()];
            this.owner = new int[grid.size()];
            this.room = new boolean[grid.size()];
            java.util.Arrays.fill(owner, -1);
        }

        Grid grid() {
            return grid;
        }

        List<Volume> volumes() {
            return List.copyOf(volumes);
        }

        Volume add(Volume volume) {
            var reach = volume.roofRect();
            if (reach.x0() < 0 || reach.z0() < 0 || reach.x1() >= width || reach.z1() >= depth
                    || volume.peak() + 1 >= height) {
                throw new IllegalStateException("a volume beyond the grid: " + volume);
            }
            volumes.add(volume);
            return volume;
        }

        /** Keeps the cells open: no volume fills them (a passage through a gatehouse). */
        void carve(int x0, int y0, int z0, int x1, int y1, int z1) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    for (int x = x0; x <= x1; x++) {
                        carved[grid.index(x, y, z)] = true;
                    }
                }
            }
        }

        /** The volume whose envelope holds the cell, if any. */
        Volume owner(int x, int y, int z) {
            if (!grid.holds(x, y, z)) {
                return null;
            }
            int found = owner[grid.index(x, y, z)];
            return found < 0 ? null : volumes.get(found);
        }

        /** Whether the cell is the room inside a volume. */
        boolean isRoom(int x, int y, int z) {
            return grid.holds(x, y, z) && room[grid.index(x, y, z)];
        }

        /** Whether the cell is open air outside every volume, nothing yet put there. */
        boolean air(int x, int y, int z) {
            if (!grid.holds(x, y, z)) {
                return y >= 1;
            }
            int index = grid.index(x, y, z);
            var role = grid.role(x, y, z);
            return y >= 1 && owner[index] < 0 && (role == Role.OUTSIDE || role == Role.CLEAR);
        }

        /** Puts a role where the air is free; false (and nothing) where it is not. */
        boolean put(int x, int y, int z, Role role, Facing facing) {
            if (!air(x, y, z) || !grid.holds(x, y, z)) {
                return false;
            }
            grid.set(x, y, z, role, facing);
            return true;
        }

        boolean put(int x, int y, int z, Role role) {
            return put(x, y, z, role, Facing.NORTH);
        }

        /** Joins the volumes into the grid: envelopes, rooms, roofs, the bottom layer and the skin that seals them. */
        Grid draw() {
            for (int pass = 0; pass < 2; pass++) {
                for (int i = 0; i < volumes.size(); i++) {
                    var volume = volumes.get(i);
                    if (volume.apart() == (pass == 1)) {
                        claim(i, volume);
                    }
                }
            }
            for (int y = 1; y < height; y++) {
                for (int z = 0; z < depth; z++) {
                    for (int x = 0; x < width; x++) {
                        int index = grid.index(x, y, z);
                        if (owner[index] >= 0) {
                            grid.set(x, y, z, room[index] ? Role.CLEAR : volumes.get(owner[index]).shell(x, y, z));
                        }
                    }
                }
            }
            for (var volume : volumes) {
                var f = volume.roofRect();
                for (int z = f.z0(); z <= f.z1(); z++) {
                    for (int x = f.x0(); x <= f.x1(); x++) {
                        int y = volume.surface(x, z);
                        if (y >= 1 && owner[grid.index(x, y, z)] < 0 && !carved[grid.index(x, y, z)]) {
                            grid.set(x, y, z, volume.roofRole(x, z), volume.up(x, z));
                        }
                    }
                }
            }
            ground();
            thicken();
            seal();
            return grid;
        }

        private void claim(int i, Volume volume) {
            var f = volume.roofRect();
            int peak = volume.peak();
            for (int y = 1; y < peak; y++) {
                for (int z = f.z0(); z <= f.z1(); z++) {
                    for (int x = f.x0(); x <= f.x1(); x++) {
                        int index = grid.index(x, y, z);
                        if (carved[index] || !volume.holds(x, y, z)) {
                            continue;
                        }
                        boolean inside = volume.inside(x, y, z);
                        int held = owner[index];
                        if (volume.apart() || held < 0) {
                            owner[index] = i;
                            room[index] = inside;
                        } else if (inside) {
                            // A wall falling in a joined volume's room gives way to it.
                            owner[index] = i;
                            room[index] = true;
                        }
                    }
                }
            }
        }

        /** The bottom layer: a floor under every room, a footing under every wall, the land elsewhere. */
        private void ground() {
            for (int z = 0; z < depth; z++) {
                for (int x = 0; x < width; x++) {
                    int above = grid.index(x, 1, z);
                    grid.set(x, 0, z, carved[above] ? Role.PAVING
                            : owner[above] < 0 ? Role.GROUND : room[above] ? Role.FLOOR : Role.PLINTH);
                }
            }
        }

        /**
         * Fills a steep roof under its steps down to the level of the step below: each course then
         * stands on the one under it, as a spire's courses do, rather than hanging over the room.
         */
        private void thicken() {
            for (int i = 0; i < volumes.size(); i++) {
                var volume = volumes.get(i);
                if (volume.rise() < 2 || volume.roof() == Roof.FLAT) {
                    continue;
                }
                var f = volume.roofRect();
                for (int z = f.z0(); z <= f.z1(); z++) {
                    for (int x = f.x0(); x <= f.x1(); x++) {
                        int surface = volume.surface(x, z);
                        for (int y = Math.max(volume.top() + 1, surface - volume.rise()); y < surface; y++) {
                            int index = grid.index(x, y, z);
                            if (owner[index] == i && room[index]) {
                                room[index] = false;
                                grid.set(x, y, z, Role.SHINGLE);
                            }
                        }
                    }
                }
            }
        }

        /** Closes every cell of a room that touches the open air with the skin of the volume it is in. */
        private void seal() {
            var exposed = new ArrayList<int[]>();
            int[][] six = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
            for (int y = 1; y < height; y++) {
                for (int z = 0; z < depth; z++) {
                    for (int x = 0; x < width; x++) {
                        if (!room[grid.index(x, y, z)]) {
                            continue;
                        }
                        for (var step : six) {
                            int nx = x + step[0];
                            int ny = y + step[1];
                            int nz = z + step[2];
                            boolean open = !grid.holds(nx, ny, nz)
                                    || (owner[grid.index(nx, ny, nz)] < 0 && !grid.role(nx, ny, nz).solid());
                            if (open) {
                                exposed.add(new int[] {x, y, z});
                                break;
                            }
                        }
                    }
                }
            }
            for (var cell : exposed) {
                int index = grid.index(cell[0], cell[1], cell[2]);
                room[index] = false;
                grid.set(cell[0], cell[1], cell[2], volumes.get(owner[index]).skinAt(cell[1]));
            }
        }

        /** The grid cut down to the levels that hold anything. */
        Grid cropped() {
            int highest = 0;
            for (int y = 0; y < height; y++) {
                for (int z = 0; z < depth; z++) {
                    for (int x = 0; x < width; x++) {
                        if (grid.role(x, y, z) != Role.OUTSIDE) {
                            highest = y;
                        }
                    }
                }
            }
            var cut = new Grid(width, highest + 2, depth);
            for (int y = 0; y <= highest; y++) {
                for (int z = 0; z < depth; z++) {
                    for (int x = 0; x < width; x++) {
                        cut.set(x, y, z, grid.role(x, y, z), grid.facing(x, y, z));
                    }
                }
            }
            return cut;
        }

        // ---- Dressing: what goes on the volumes once they stand. ----

        /**
         * Windows in a volume's walls at level {@code y}, {@code tall} cells high, on the beat of
         * {@code every} cells counted from both ends of each wall: only in a plain wall of that volume
         * with the room behind it and the open air before it.
         */
        void windows(Volume volume, int y, int tall, int every) {
            var rect = volume.rectAt(y);
            for (var cell : rect.ring()) {
                int x = cell[0];
                int z = cell[1];
                if (rect.isCorner(x, z)) {
                    continue;
                }
                int along = rect.along(x, z);
                int cells = rect.side(x, z) - 2;
                if (Math.min(along, cells + 1 - along) % every != 0) {
                    continue;
                }
                var out = rect.outward(x, z);
                boolean fits = true;
                for (int up = 0; up < tall && fits; up++) {
                    int level = y + up;
                    var role = grid.role(x, level, z);
                    fits = owner(x, level, z) == volume && !isRoom(x, level, z)
                            && (role == Role.WALL || role == Role.GABLE || role == Role.MASONRY || role == Role.BASE)
                            && air(x + out.dx(), level, z + out.dz())
                            && isRoom(x - out.dx(), level, z - out.dz());
                }
                if (fits) {
                    for (int up = 0; up < tall; up++) {
                        grid.set(x, y + up, z, Role.WINDOW, out);
                    }
                }
            }
        }

        /** Stone brackets under the overhang of a jetty, every other cell and at the corners. */
        void jettyCorbels(Volume volume) {
            if (volume.plate() <= 1) {
                return;
            }
            var base = volume.base();
            for (var cell : volume.upper().ring()) {
                int x = cell[0];
                int z = cell[1];
                if (base.contains(x, z)) {
                    continue;
                }
                var in = z < base.z0() ? Facing.SOUTH : z > base.z1() ? Facing.NORTH : x < base.x0() ? Facing.EAST
                        : Facing.WEST;
                boolean corner = volume.upper().isCorner(x, z);
                if (corner || volume.upper().along(x, z) % 2 == 0) {
                    put(x, volume.plate() - 1, z, Role.CORBEL, in);
                }
            }
        }

        /** Stone brackets under the eaves of an overhanging roof, at every cell along the walls. */
        void eaveCorbels(Volume volume) {
            var f = volume.roofRect();
            var u = volume.upper();
            for (var cell : f.ring()) {
                int x = cell[0];
                int z = cell[1];
                if (f.isCorner(x, z)) {
                    continue;
                }
                var out = f.outward(x, z);
                if (!u.onEdge(x - out.dx(), z - out.dz())) {
                    continue;
                }
                put(x, volume.surface(x, z) - 1, z, Role.CORBEL, out.rotated(2));
            }
        }

        /**
         * The parapet round a flat roof: on the walls' rim, or out on stone brackets a cell beyond it
         * ({@code corbelled}), merlons standing on it every other cell with the corners always one,
         * and a pinnacle over each corner.
         */
        void crenellate(Volume volume, boolean corbelled) {
            int deck = volume.top() + 1;
            var ring = corbelled ? volume.upper().grown(1) : volume.upper();
            for (var cell : ring.ring()) {
                int x = cell[0];
                int z = cell[1];
                if (corbelled) {
                    var in = ring.outward(x, z).rotated(2);
                    if (!ring.isCorner(x, z)) {
                        put(x, deck - 1, z, Role.CORBEL, in);
                    }
                    if (!put(x, deck, z, Role.MASONRY)) {
                        continue;
                    }
                } else if (!grid.role(x, deck, z).solid() || withinAnother(volume, x, z)) {
                    // The rim where another volume joins on is no edge of the roof: no merlons across the join.
                    continue;
                }
                int along = ring.along(x, z);
                boolean merlon = along % 2 == 0 || along == ring.side(x, z) - 1;
                if (merlon && put(x, deck + 1, z, Role.MASONRY) && ring.isCorner(x, z)) {
                    put(x, deck + 2, z, Role.PARAPET);
                }
            }
        }

        private boolean withinAnother(Volume volume, int x, int z) {
            return volumes.stream().anyMatch(other -> other != volume && !other.apart() && other.upper().within(x, z));
        }

        /** A stone finial over the top of a spire. */
        void finial(Volume volume) {
            var f = volume.roofRect();
            for (int z = f.z0(); z <= f.z1(); z++) {
                for (int x = f.x0(); x <= f.x1(); x++) {
                    if (volume.roof() == Roof.HIP && volume.isRidge(x, z) && f.width() == f.depth()) {
                        int y = volume.surface(x, z);
                        put(x, y + 1, z, Role.PARAPET);
                    }
                }
            }
        }
    }
}
