package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.core.building.Facing;
import java.util.Collections;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * What can be counted in a structure, as named numbers: how much of its walls is window, how much
 * of its floor is left to walk on, what it takes to house one sleeper. A sound structure is not
 * yet a good one; these are what a {@link Refinement} holds a generator to, and what a
 * {@link Survey} spreads out over many seeds to show where the generator is weak.
 */
public final class Measures {

    /** The cells of the grid, walls and eaves included. */
    public static final String FOOTPRINT = "footprint";
    public static final String HEIGHT = "height";
    /** The cells the structure puts a block in. */
    public static final String BLOCKS = "blocks";
    /** The floor inside, every storey counted. */
    public static final String FLOOR = "floor";
    /** The share of the floor inside left free to stand on (no bed, no stair). */
    public static final String FREE_FLOOR = "free_floor_share";
    public static final String WINDOWS = "windows";
    /** The share of the walls' face (wall, base course and beams) that is window. */
    public static final String WINDOW_SHARE = "window_share";
    public static final String BEDS = "beds";
    public static final String LIGHTS = "lights";
    public static final String FLOOR_PER_BED = "floor_per_bed";
    public static final String BLOCKS_PER_BED = "blocks_per_bed";
    /** The share of the blocks that are roof. */
    public static final String ROOF_SHARE = "roof_share";
    /** How many kinds of solid part the structure is built of: footing, base, wall, post, beam, roof, ridge, chimney... */
    public static final String SHELL_ROLES = "shell_roles";
    /** How far the door is from the middle of its wall: 0 in the middle, 1 at a corner. */
    public static final String DOOR_OFFSET = "door_offset";
    /** The cells that furnish the rooms ({@link Furnishing}): hearth, tables, seats, chests, cases, rugs. Beds are not counted. */
    public static final String FURNISHINGS = "furnishings";

    private Measures() {
    }

    public static NavigableMap<String, Double> of(StructurePlan plan) {
        var grid = plan.grid();
        int blocks = 0;
        int floor = 0;
        int free = 0;
        int windows = 0;
        int walls = 0;
        int roof = 0;
        int furnishings = 0;
        var shell = java.util.EnumSet.noneOf(Role.class);
        for (int y = 0; y < grid.height(); y++) {
            for (int z = 0; z < grid.depth(); z++) {
                for (int x = 0; x < grid.width(); x++) {
                    var role = grid.role(x, y, z);
                    if (role.built()) {
                        blocks++;
                        if (role.solid()) {
                            shell.add(role);
                        }
                    }
                    if (Furnishing.PIECES.contains(role) && y > 0) {
                        furnishings++;
                    }
                    switch (role) {
                        case WINDOW -> windows++;
                        case WALL, BASE, BEAM -> walls++;
                        case ROOF, RIDGE -> roof++;
                        case FLOOR -> {
                            if (inside(grid, x, y + 1, z)) {
                                floor++;
                                if (open(grid, x, y + 1, z) && open(grid, x, y + 2, z)) {
                                    free++;
                                }
                            }
                        }
                        default -> {
                        }
                    }
                }
            }
        }
        int beds = plan.anchors(Anchor.Kind.BED).size();
        var measures = new TreeMap<String, Double>();
        measures.put(FOOTPRINT, (double) grid.width() * grid.depth());
        measures.put(HEIGHT, (double) grid.height());
        measures.put(BLOCKS, (double) blocks);
        measures.put(FLOOR, (double) floor);
        measures.put(FREE_FLOOR, share(free, floor));
        measures.put(WINDOWS, (double) windows);
        measures.put(WINDOW_SHARE, share(windows, windows + walls));
        measures.put(BEDS, (double) beds);
        measures.put(LIGHTS, (double) plan.anchors(Anchor.Kind.LIGHT).size());
        measures.put(FLOOR_PER_BED, share(floor, beds));
        measures.put(BLOCKS_PER_BED, share(blocks, beds));
        measures.put(ROOF_SHARE, share(roof, blocks));
        measures.put(SHELL_ROLES, (double) shell.size());
        measures.put(DOOR_OFFSET, doorOffset(plan));
        measures.put(FURNISHINGS, (double) furnishings);
        return Collections.unmodifiableNavigableMap(measures);
    }

    /** A cell over a floor that is room: not a wall standing on the floor's edge, not the sky. */
    private static boolean inside(Grid grid, int x, int y, int z) {
        if (!grid.holds(x, y, z)) {
            return false;
        }
        var role = grid.role(x, y, z);
        return role != Role.OUTSIDE && !role.solid() || role == Role.STEP;
    }

    private static boolean open(Grid grid, int x, int y, int z) {
        return grid.holds(x, y, z) && grid.role(x, y, z).matter() == Role.Matter.OPEN;
    }

    private static double share(int part, int whole) {
        return whole == 0 ? 0 : (double) part / whole;
    }

    private static double doorOffset(StructurePlan plan) {
        var doors = plan.anchors(Anchor.Kind.ENTRANCE);
        if (doors.isEmpty()) {
            return 0;
        }
        var door = doors.getFirst();
        boolean alongX = plan.front() == Facing.NORTH || plan.front() == Facing.SOUTH;
        // The wall's ends, found from the door outwards: eaves make the grid wider than the house.
        int at = alongX ? door.x() : door.z();
        int low = at;
        int high = at;
        while (walled(plan.grid(), alongX, low - 1, door)) {
            low--;
        }
        while (walled(plan.grid(), alongX, high + 1, door)) {
            high++;
        }
        double half = (high - low) / 2.0;
        return half == 0 ? 0 : Math.abs(at - (low + half)) / half;
    }

    private static boolean walled(Grid grid, boolean alongX, int at, Anchor door) {
        int x = alongX ? at : door.x();
        int z = alongX ? door.z() : at;
        return grid.holds(x, door.y(), z) && grid.role(x, door.y(), z).built();
    }
}
