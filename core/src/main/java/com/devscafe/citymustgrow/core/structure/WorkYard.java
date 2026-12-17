package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.core.building.Facing;
import java.util.ArrayList;
import java.util.List;

/**
 * The work yard of a workshop, as its {@link WorkshopDesign} draws it: the rows between the lot's
 * edge and the house's front, whichever side of the lot that is, seen always the same way.
 *
 * <p>In the yard's own terms {@code row} 0 is the lot's edge (where the street is) and the rows
 * run towards the house, the last one ({@code rows() - 1}) under its eaves; {@code along} runs
 * across the yard, from 0 to {@code length() - 1}. A {@link Facing} given to the yard is in the same
 * terms: {@link Facing#NORTH} is towards the street, {@link Facing#SOUTH} towards the house,
 * {@link Facing#WEST} and {@link Facing#EAST} along the yard. The yard turns it to the lot's
 * (as it turns the cells), so a design is drawn once.
 *
 * <p>Before a design draws, the yard is paved, fenced on its three outer sides but for the way in
 * ({@link #door()}: the column of the house's door, kept clear by the design), with a lantern on
 * each outer corner. A design may take any of it away.
 */
public final class WorkYard {

    /** How high over the yard's ground a design may build. */
    public static final int HEIGHT = 9;

    private final Grid grid;
    private final Facing side;
    private final int rows;
    private final int door;
    private final int grade;
    private final long seed;
    private final List<Anchor> anchors = new ArrayList<>();
    private final List<Role> placed = new ArrayList<>();

    WorkYard(Grid grid, Facing side, int rows, int door, int grade, long seed) {
        this.grid = grid;
        this.side = side;
        this.rows = rows;
        this.door = door;
        this.grade = grade;
        this.seed = seed;
    }

    /** How many rows deep the yard is. */
    public int rows() {
        return rows;
    }

    /** How long the yard is, across the lot. */
    public int length() {
        return side.dx() == 0 ? grid.width() : grid.depth();
    }

    /** The column ({@code along}) of the house's door: the way in runs down it, from row 0 to the house. */
    public int door() {
        return door;
    }

    /** The workshop's grade: 1, 2 or 3. */
    public int grade() {
        return grade;
    }

    /** A seed of the yard's own, for whatever a design draws by chance. */
    public long seed() {
        return seed;
    }

    /** Whether the yard has this cell ({@code y} from 0, the ground, up to {@link #HEIGHT}). */
    public boolean holds(int row, int along, int y) {
        return row >= 0 && row < rows && along >= 0 && along < length() && y >= 0 && y <= HEIGHT;
    }

    public Role role(int row, int along, int y) {
        var at = cell(row, along);
        return grid.role(at[0], y, at[1]);
    }

    /** Puts a role in a cell of the yard, facing {@code facing} in the yard's terms. */
    public void set(int row, int along, int y, Role role, Facing facing) {
        if (!holds(row, along, y)) {
            throw new IndexOutOfBoundsException("no cell " + row + " " + along + " " + y + " in a yard of " + rows + " by "
                    + length());
        }
        var at = cell(row, along);
        grid.set(at[0], y, at[1], role, turn(facing));
    }

    public void set(int row, int along, int y, Role role) {
        set(row, along, y, role, Facing.NORTH);
    }

    /**
     * Puts one of the workshop's workstations at the cell, on the ground, facing {@code into}
     * (the side a worker stands on): it is the trade's job site there.
     */
    public void station(int row, int along, Role station, Facing into) {
        set(row, along, 1, station, into);
        var at = cell(row, along);
        anchors.add(new Anchor(Anchor.Kind.WORKSTATION, at[0], 1, at[1], turn(into)));
        placed.add(station);
    }

    /** Marks a cell on the ground as where a craftsman stands to work, looking {@code towards}. */
    public void spot(int row, int along, Facing towards) {
        var at = cell(row, along);
        anchors.add(new Anchor(Anchor.Kind.WORK_SPOT, at[0], 1, at[1], turn(towards)));
    }

    /** The workstations the design has placed so far. */
    public List<Role> placed() {
        return List.copyOf(placed);
    }

    List<Anchor> anchors() {
        return List.copyOf(anchors);
    }

    /** The cell of the yard's {@code row} and {@code along}, as the grid's x and z. */
    int[] cell(int row, int along) {
        return switch (side) {
            case NORTH -> new int[] {along, row};
            case SOUTH -> new int[] {along, grid.depth() - 1 - row};
            case WEST -> new int[] {row, along};
            case EAST -> new int[] {grid.width() - 1 - row, along};
        };
    }

    /** A facing in the yard's terms, as the grid's. */
    Facing turn(Facing facing) {
        // Towards the street is the side the yard is on; along the yard runs along the lot's other axis.
        return switch (side) {
            case NORTH -> facing;
            case SOUTH -> switch (facing) {
                case NORTH -> Facing.SOUTH;
                case SOUTH -> Facing.NORTH;
                default -> facing;
            };
            case WEST -> switch (facing) {
                case NORTH -> Facing.WEST;
                case SOUTH -> Facing.EAST;
                case WEST -> Facing.NORTH;
                case EAST -> Facing.SOUTH;
            };
            case EAST -> switch (facing) {
                case NORTH -> Facing.EAST;
                case SOUTH -> Facing.WEST;
                case WEST -> Facing.NORTH;
                case EAST -> Facing.SOUTH;
            };
        };
    }
}
