package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.core.building.Facing;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * The checks on a structure's cells, whoever drew them: nothing hangs in the air (support), every
 * bed and every lookout can be walked to from the door (paths), there is room to stand on the whole floor (headroom),
 * the weather only gets in by the doors (sealing) and doors and beds are whole. Paths and headroom
 * are checked for each {@link AgentProfile} the structure is for.
 *
 * <p>The structure is taken to stand in level land, as a lot's levelling leaves it: its bottom
 * layer takes the place of the land's top block, so the land around (and whatever of the bottom
 * layer is left {@link Role#OUTSIDE}) is as high as its floor.
 */
public final class VoxelValidator {

    private static final int[][] SIX = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    private VoxelValidator() {
    }

    public static List<Flaw> check(StructurePlan plan, List<AgentProfile> agents) {
        var flaws = new ArrayList<Flaw>();
        support(plan.grid(), flaws);
        overhangs(plan.grid(), flaws);
        wholeness(plan, flaws);
        sealing(plan, flaws);
        for (var agent : agents) {
            headroom(plan.grid(), agent, flaws);
            paths(plan, agent, flaws);
        }
        return List.copyOf(flaws);
    }

    /** Every solid cell holds on to the ground through other solid cells; a detail has a solid cell under it. */
    private static void support(Grid grid, List<Flaw> flaws) {
        var held = new boolean[grid.size()];
        var queue = new ArrayDeque<int[]>();
        for (int z = 0; z < grid.depth(); z++) {
            for (int x = 0; x < grid.width(); x++) {
                if (grid.role(x, 0, z).solid()) {
                    held[grid.index(x, 0, z)] = true;
                    queue.add(new int[] {x, 0, z});
                }
            }
        }
        while (!queue.isEmpty()) {
            var cell = queue.poll();
            for (var step : SIX) {
                int x = cell[0] + step[0];
                int y = cell[1] + step[1];
                int z = cell[2] + step[2];
                if (grid.holds(x, y, z) && grid.role(x, y, z).solid() && !held[grid.index(x, y, z)]) {
                    held[grid.index(x, y, z)] = true;
                    queue.add(new int[] {x, y, z});
                }
            }
        }
        forEachCell(grid, (x, y, z) -> {
            var role = grid.role(x, y, z);
            boolean hangs = role.solid() && !held[grid.index(x, y, z)];
            // A hatch hangs from the floor round it, as a door's upper half from its lower one.
            // So does a shelf from its wall; a pot or a book case stands on a table or a case as on the floor.
            boolean unfounded = role.detail() && role != Role.DOOR_UPPER && role != Role.INNER_DOOR_UPPER
                    && !(role == Role.HATCH || role == Role.SHELF ? besideSolid(grid, x, y, z)
                    : isGround(grid, x, y - 1, z) || grid.role(x, y - 1, z).carries());
            if (hangs || unfounded) {
                flaws.add(new Flaw(Flaw.Kind.UNSUPPORTED, x, y, z, ""));
            }
        });
    }

    /** What a roof is made of, where it covers what is under it. */
    private static final java.util.Set<Role> ROOFING = java.util.EnumSet.of(Role.ROOF, Role.RIDGE, Role.SHINGLE, Role.AWNING);
    /** The faces of a building a roof must overhang. Posts are not: an eave may rest on its posts. */
    private static final java.util.Set<Role> FACES = java.util.EnumSet.of(Role.WALL, Role.GABLE, Role.BASE, Role.BEAM,
            Role.MASONRY, Role.DRESSED, Role.WEATHERED, Role.WINDOW, Role.STAINED, Role.CHIMNEY, Role.DOOR_UPPER);

    /**
     * No sloped roof ends flush with a wall: wherever the top of a wall carries a slope (a step or a
     * whole block of the roof's), the column outside that wall has roof over it, the wall's height or
     * higher (an eave along a side, a verge past a gable end). A roof ending against another wall
     * (a tower it meets) is no flush end. A flat roof lies on its walls by design, and is not asked.
     */
    private static void overhangs(Grid grid, List<Flaw> flaws) {
        forEachCell(grid, (x, y, z) -> {
            var top = grid.role(x, y + 1, z);
            if (!FACES.contains(grid.role(x, y, z)) || (top != Role.ROOF && top != Role.SHINGLE)) {
                return;
            }
            for (var side : Facing.values()) {
                int ox = x + side.dx();
                int oz = z + side.dz();
                var out = grid.role(ox, y, oz);
                if (out.solid() || out.matter() == Role.Matter.DOOR) {
                    continue;
                }
                boolean covered = false;
                for (int over = y; over < grid.height() && !covered; over++) {
                    covered = ROOFING.contains(grid.role(ox, over, oz));
                }
                boolean against = false;
                for (var beside : Facing.values()) {
                    var next = grid.role(ox + beside.dx(), y, oz + beside.dz());
                    against |= !(ox + beside.dx() == x && oz + beside.dz() == z) && next.solid() && !ROOFING.contains(next);
                }
                if (!covered && !against) {
                    flaws.add(new Flaw(Flaw.Kind.FLUSH_ROOF, x, y, z, ""));
                    return;
                }
            }
        });
    }

    /** Doors have both halves, one over the other; beds too, foot then head, turned alike. */
    private static void wholeness(StructurePlan plan, List<Flaw> flaws) {
        var grid = plan.grid();
        for (var door : plan.anchors(Anchor.Kind.ENTRANCE)) {
            if (grid.role(door.x(), door.y(), door.z()) != Role.DOOR_LOWER
                    || grid.role(door.x(), door.y() + 1, door.z()) != Role.DOOR_UPPER) {
                flaws.add(new Flaw(Flaw.Kind.BROKEN_DOOR, door.x(), door.y(), door.z(), ""));
            }
        }
        for (var bed : plan.anchors(Anchor.Kind.BED)) {
            int headX = bed.x() + bed.facing().dx();
            int headZ = bed.z() + bed.facing().dz();
            boolean whole = grid.role(bed.x(), bed.y(), bed.z()) == Role.BED_FOOT
                    && grid.role(headX, bed.y(), headZ) == Role.BED_HEAD
                    && grid.facing(bed.x(), bed.y(), bed.z()) == bed.facing()
                    && grid.facing(headX, bed.y(), headZ) == bed.facing();
            if (!whole) {
                flaws.add(new Flaw(Flaw.Kind.BROKEN_BED, bed.x(), bed.y(), bed.z(), ""));
            }
        }
    }

    /**
     * From the cell inside each door the air must not reach the edge of the structure: it would
     * have found a hole in a wall, the roof or the floor.
     */
    private static void sealing(StructurePlan plan, List<Flaw> flaws) {
        var grid = plan.grid();
        var seen = new boolean[grid.size()];
        var queue = new ArrayDeque<int[]>();
        for (var door : plan.anchors(Anchor.Kind.ENTRANCE)) {
            int x = door.x() - door.facing().dx();
            int z = door.z() - door.facing().dz();
            if (grid.holds(x, door.y(), z) && airy(grid, x, door.y(), z) && !seen[grid.index(x, door.y(), z)]) {
                seen[grid.index(x, door.y(), z)] = true;
                queue.add(new int[] {x, door.y(), z});
            }
        }
        while (!queue.isEmpty()) {
            var cell = queue.poll();
            if (cell[0] == 0 || cell[0] == grid.width() - 1 || cell[2] == 0 || cell[2] == grid.depth() - 1
                    || cell[1] == 0 || cell[1] == grid.height() - 1) {
                flaws.add(new Flaw(Flaw.Kind.LEAK, cell[0], cell[1], cell[2], ""));
                return;
            }
            for (var step : SIX) {
                int x = cell[0] + step[0];
                int y = cell[1] + step[1];
                int z = cell[2] + step[2];
                if (grid.holds(x, y, z) && airy(grid, x, y, z) && !seen[grid.index(x, y, z)]) {
                    seen[grid.index(x, y, z)] = true;
                    queue.add(new int[] {x, y, z});
                }
            }
        }
    }

    /** Whether air passes through the cell: it is neither solid nor a door, nor the land left as it was. */
    static boolean airy(Grid grid, int x, int y, int z) {
        var matter = grid.role(x, y, z).matter();
        return matter != Role.Matter.SOLID && matter != Role.Matter.DOOR && !isLand(grid, x, y, z);
    }

    /** Wherever a floor is free, on the ground or upstairs, the agent stands upright on it. */
    private static void headroom(Grid grid, AgentProfile agent, List<Flaw> flaws) {
        forEachCell(grid, (x, y, z) -> {
            if (grid.role(x, y, z) == Role.FLOOR && open(grid, x, y + 1, z, agent) && !stands(grid, x, y + 1, z, agent)) {
                flaws.add(new Flaw(Flaw.Kind.LOW_CEILING, x, y + 1, z, agent.name()));
            }
        });
    }

    /**
     * From the land around the structure the agent walks, a step up or a drop down at a time, to a
     * cell beside every bed. The search goes one cell beyond the structure all round, where the
     * land is.
     */
    private static void paths(StructurePlan plan, AgentProfile agent, List<Flaw> flaws) {
        var grid = plan.grid();
        int width = grid.width() + 2;
        int depth = grid.depth() + 2;
        int height = grid.height() + 1;
        var reached = new boolean[width * depth * height];
        var queue = new ArrayDeque<int[]>();
        for (int z = -1; z <= grid.depth(); z++) {
            for (int x = -1; x <= grid.width(); x++) {
                boolean around = x == -1 || x == grid.width() || z == -1 || z == grid.depth();
                if (around && stands(grid, x, 1, z, agent)) {
                    reached[(depth + z + 1) * width + x + 1] = true;
                    queue.add(new int[] {x, 1, z});
                }
            }
        }
        while (!queue.isEmpty()) {
            var cell = queue.poll();
            for (var facing : Facing.values()) {
                int x = cell[0] + facing.dx();
                int z = cell[2] + facing.dz();
                if (x < -1 || x > grid.width() || z < -1 || z > grid.depth()) {
                    continue;
                }
                for (int y = cell[1] - agent.maxDrop(); y <= cell[1] + agent.stepUp(); y++) {
                    int index = ((y * depth) + z + 1) * width + x + 1;
                    if (y < 1 || y >= height || reached[index] || !stands(grid, x, y, z, agent)
                            || !clearBetween(grid, cell, x, y, z, agent)) {
                        continue;
                    }
                    reached[index] = true;
                    queue.add(new int[] {x, y, z});
                }
            }
        }
        trapped(grid, agent, reached, flaws);
        for (var bed : plan.anchors(Anchor.Kind.BED)) {
            boolean beside = false;
            for (var cell : new int[][] {{bed.x(), bed.z()}, {bed.x() + bed.facing().dx(), bed.z() + bed.facing().dz()}}) {
                for (var side : Facing.values()) {
                    int x = cell[0] + side.dx();
                    int z = cell[1] + side.dz();
                    beside |= x >= -1 && x <= grid.width() && z >= -1 && z <= grid.depth() && bed.y() < height
                            && reached[((bed.y() * depth) + z + 1) * width + x + 1];
                }
            }
            if (!beside) {
                flaws.add(new Flaw(Flaw.Kind.NO_PATH, bed.x(), bed.y(), bed.z(), agent.name()));
            }
        }
        // A workstation is worked from beside it, as a bed is got into.
        for (var station : plan.anchors(Anchor.Kind.WORKSTATION)) {
            boolean beside = false;
            for (var side : Facing.values()) {
                int x = station.x() + side.dx();
                int z = station.z() + side.dz();
                beside |= x >= -1 && x <= grid.width() && z >= -1 && z <= grid.depth() && station.y() < height
                        && reached[((station.y() * depth) + z + 1) * width + x + 1];
            }
            if (!beside) {
                flaws.add(new Flaw(Flaw.Kind.NO_PATH, station.x(), station.y(), station.z(), agent.name()));
            }
        }
        // A lookout, and a spot a craftsman works from, are places to stand on: the agent gets to the very cell.
        var standing = new java.util.ArrayList<>(plan.anchors(Anchor.Kind.LOOKOUT));
        standing.addAll(plan.anchors(Anchor.Kind.WORK_SPOT));
        for (var lookout : standing) {
            boolean there = lookout.y() >= 1 && lookout.y() < height && grid.holds(lookout.x(), 0, lookout.z())
                    && reached[((lookout.y() * depth) + lookout.z() + 1) * width + lookout.x() + 1];
            if (!there) {
                flaws.add(new Flaw(Flaw.Kind.NO_PATH, lookout.x(), lookout.y(), lookout.z(), agent.name()));
            }
        }
    }

    /**
     * No one is shut in under the open sky: from every place the agent stands there on the ground
     * (where it may be born, pushed or set down: a field, a yard, a pen) or walks into from outside,
     * it walks out again. Indoors is left out: there the stock one walks over (barrels, the tables
     * of a trade) is no ground to this check, and would show pockets no one is in. A walk back from the land around, each step taken the other way,
     * finds the places with a way out; the first ground place without one is the flaw (playtest
     * 2026-12-19: a field's water channel, which no villager wades, left half the field with no gap
     * in its fence, and the farmers in it were shut in for good).
     */
    private static void trapped(Grid grid, AgentProfile agent, boolean[] reached, List<Flaw> flaws) {
        int width = grid.width() + 2;
        int depth = grid.depth() + 2;
        int height = grid.height() + 1;
        var free = new boolean[width * depth * height];
        var queue = new ArrayDeque<int[]>();
        for (int z = -1; z <= grid.depth(); z++) {
            for (int x = -1; x <= grid.width(); x++) {
                boolean around = x == -1 || x == grid.width() || z == -1 || z == grid.depth();
                if (around && stands(grid, x, 1, z, agent)) {
                    free[(depth + z + 1) * width + x + 1] = true;
                    queue.add(new int[] {x, 1, z});
                }
            }
        }
        while (!queue.isEmpty()) {
            var cell = queue.poll();
            for (var facing : Facing.values()) {
                int x = cell[0] + facing.dx();
                int z = cell[2] + facing.dz();
                if (x < -1 || x > grid.width() || z < -1 || z > grid.depth()) {
                    continue;
                }
                // A step from (x, y, z) up or down to the cell: up at most stepUp, down at most maxDrop.
                for (int y = cell[1] - agent.stepUp(); y <= cell[1] + agent.maxDrop(); y++) {
                    int index = ((y * depth) + z + 1) * width + x + 1;
                    if (y < 1 || y >= height || free[index] || !stands(grid, x, y, z, agent)
                            || !clearBetween(grid, new int[] {x, y, z}, cell[0], cell[1], cell[2], agent)) {
                        continue;
                    }
                    free[index] = true;
                    queue.add(new int[] {x, y, z});
                }
            }
        }
        for (int y = 1; y < height; y++) {
            for (int z = 0; z < grid.depth(); z++) {
                for (int x = 0; x < grid.width(); x++) {
                    int index = ((y * depth) + z + 1) * width + x + 1;
                    if (!free[index] && (reached[index] || y == 1) && underSky(grid, x, y, z) && stands(grid, x, y, z, agent)) {
                        flaws.add(new Flaw(Flaw.Kind.TRAPPED, x, y, z, agent.name()));
                        return;
                    }
                }
            }
        }
    }

    /** Whether nothing but air (or what one walks through) is over the cell: one may be set down there from above. */
    private static boolean underSky(Grid grid, int x, int y, int z) {
        for (int over = y; over < grid.height(); over++) {
            if (grid.role(x, over, z).matter() != Role.Matter.OPEN) {
                return false;
            }
        }
        return true;
    }

    /** Whether a solid cell is beside the cell, on its level. */
    private static boolean besideSolid(Grid grid, int x, int y, int z) {
        for (var side : Facing.values()) {
            if (grid.role(x + side.dx(), y, z + side.dz()).solid()) {
                return true;
            }
        }
        return false;
    }

    /** Stepping up, the head clears the cells over where it stood; dropping, those over where it lands. */
    private static boolean clearBetween(Grid grid, int[] from, int x, int y, int z, AgentProfile agent) {
        for (int over = from[1] + agent.height(); over < y + agent.height(); over++) {
            if (!open(grid, from[0], over, from[2], agent)) {
                return false;
            }
        }
        for (int over = y + agent.height(); over < from[1] + agent.height(); over++) {
            if (!open(grid, x, over, z, agent)) {
                return false;
            }
        }
        return true;
    }

    /** Whether the agent stands at the cell: ground under it and its whole height free. */
    private static boolean stands(Grid grid, int x, int y, int z, AgentProfile agent) {
        if (!isGround(grid, x, y - 1, z)) {
            return false;
        }
        for (int over = y; over < y + agent.height(); over++) {
            if (!open(grid, x, over, z, agent)) {
                return false;
            }
        }
        return true;
    }

    /** Whether the agent can be in the cell. Around the structure the air is free down to the land. */
    private static boolean open(Grid grid, int x, int y, int z, AgentProfile agent) {
        if (!grid.holds(x, y, z)) {
            return y >= 1;
        }
        if (isLand(grid, x, y, z)) {
            return false;
        }
        // A shutter is a trapdoor folded back against its wall: one walks past it, and so does the
        // game's path-finding (a trapdoor costs nothing to walk through).
        if (grid.role(x, y, z) == Role.SHUTTER) {
            return true;
        }
        return switch (grid.role(x, y, z).matter()) {
            case OPEN -> true;
            case DOOR -> agent.opensDoors();
            case SOLID, FURNITURE -> false;
        };
    }

    /** Whether the cell carries: a solid one, or the land the structure stands in. */
    private static boolean isGround(Grid grid, int x, int y, int z) {
        return y < 0 || (grid.holds(x, y, z) ? grid.role(x, y, z).solid() || isLand(grid, x, y, z) : y == 0);
    }

    /** Whether the cell is land the structure leaves as it is: its bottom layer, where it builds nothing. */
    private static boolean isLand(Grid grid, int x, int y, int z) {
        return y == 0 && grid.role(x, y, z) == Role.OUTSIDE;
    }

    @FunctionalInterface
    private interface CellVisitor {
        void visit(int x, int y, int z);
    }

    private static void forEachCell(Grid grid, CellVisitor visitor) {
        for (int y = 0; y < grid.height(); y++) {
            for (int z = 0; z < grid.depth(); z++) {
                for (int x = 0; x < grid.width(); x++) {
                    visitor.visit(x, y, z);
                }
            }
        }
    }
}
