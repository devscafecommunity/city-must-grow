package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.core.building.Facing;
import java.util.Arrays;

/**
 * The cells of a structure, in its own coordinates: one {@code short} each (index
 * {@code y·W·D + z·W + x}), holding a {@link Role} and a {@link Facing}, and no object per cell.
 * Every cell starts {@link Role#OUTSIDE}.
 */
public final class Grid {

    private static final int ROLE_MASK = 0xFF;
    private static final int FACING_SHIFT = 8;
    private static final Facing[] FACINGS = Facing.values();

    private final int width;
    private final int height;
    private final int depth;
    private final short[] cells;

    public Grid(int width, int height, int depth) {
        if (width <= 0 || height <= 0 || depth <= 0) {
            throw new IllegalArgumentException("grid size must be positive: " + width + "x" + height + "x" + depth);
        }
        this.width = width;
        this.height = height;
        this.depth = depth;
        this.cells = new short[width * height * depth];
    }

    private Grid(int width, int height, int depth, short[] cells) {
        this.width = width;
        this.height = height;
        this.depth = depth;
        this.cells = cells;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public int depth() {
        return depth;
    }

    public int size() {
        return cells.length;
    }

    public boolean holds(int x, int y, int z) {
        return x >= 0 && x < width && y >= 0 && y < height && z >= 0 && z < depth;
    }

    public int index(int x, int y, int z) {
        return (y * depth + z) * width + x;
    }

    /** The cell's role; {@link Role#OUTSIDE} beyond the grid. */
    public Role role(int x, int y, int z) {
        return holds(x, y, z) ? Role.of(cells[index(x, y, z)] & ROLE_MASK) : Role.OUTSIDE;
    }

    public Facing facing(int x, int y, int z) {
        return holds(x, y, z) ? FACINGS[(cells[index(x, y, z)] >> FACING_SHIFT) & 3] : Facing.NORTH;
    }

    public void set(int x, int y, int z, Role role) {
        set(x, y, z, role, Facing.NORTH);
    }

    public void set(int x, int y, int z, Role role, Facing facing) {
        if (!holds(x, y, z)) {
            throw new IndexOutOfBoundsException("no cell " + x + " " + y + " " + z + " in " + width + "x" + height + "x" + depth);
        }
        cells[index(x, y, z)] = (short) (role.ordinal() | facing.ordinal() << FACING_SHIFT);
    }

    public Grid copy() {
        return new Grid(width, height, depth, cells.clone());
    }

    /** The same structure with x and z swapped: mirrored on its diagonal, facings and all. */
    public Grid transposed() {
        var turned = new Grid(depth, height, width);
        for (int y = 0; y < height; y++) {
            for (int z = 0; z < depth; z++) {
                for (int x = 0; x < width; x++) {
                    turned.set(z, y, x, role(x, y, z), transposed(facing(x, y, z)));
                }
            }
        }
        return turned;
    }

    /** {@code facing} with x and z swapped: north and west trade places, south and east too. */
    public static Facing transposed(Facing facing) {
        return switch (facing) {
            case NORTH -> Facing.WEST;
            case WEST -> Facing.NORTH;
            case SOUTH -> Facing.EAST;
            case EAST -> Facing.SOUTH;
        };
    }

    /**
     * The structure as text, a slice per level from the ground up, north at the top: each cell its
     * role's letter, a roof step the arrow of its way up. What golden tests and people read.
     */
    public String render() {
        var text = new StringBuilder();
        for (int y = 0; y < height; y++) {
            text.append("y=").append(y).append('\n');
            for (int z = 0; z < depth; z++) {
                for (int x = 0; x < width; x++) {
                    var role = role(x, y, z);
                    text.append(role == Role.ROOF ? arrow(facing(x, y, z)) : role.symbol());
                }
                text.append('\n');
            }
        }
        return text.toString();
    }

    private static char arrow(Facing facing) {
        return switch (facing) {
            case NORTH -> '^';
            case EAST -> '>';
            case SOUTH -> 'v';
            case WEST -> '<';
        };
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Grid grid && width == grid.width && height == grid.height && depth == grid.depth
                && Arrays.equals(cells, grid.cells);
    }

    @Override
    public int hashCode() {
        return 31 * (31 * (31 * width + height) + depth) + Arrays.hashCode(cells);
    }
}
