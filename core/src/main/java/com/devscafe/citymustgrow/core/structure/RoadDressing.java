package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.building.Facing;
import com.devscafe.citymustgrow.core.building.Placement;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * A road dressed by {@link RoadDresser}: its cells in world coordinates, each with the {@link Role}
 * it plays (the palette turns them into blocks at the very end, as for any structure), and the
 * stretches of its centreline where nothing was laid: water, for a bridge to be built over, and
 * land not surveyed yet.
 *
 * <p>The cells are sparse and in the world's own coordinates rather than a {@link Grid}: a road is
 * long and thin and bends, and the box round a diagonal road of a few hundred blocks is almost all
 * empty. {@link #draw()} gives the grid of a short stretch, to read it as text or render it.
 *
 * @param cells      every cell, sorted from the bottom up, then north to south, then west to east
 * @param bridges    the stretches over water, in order along the road
 * @param unsurveyed the stretches over land whose height is not known yet, in order
 */
public record RoadDressing(List<Cell> cells, List<Bridge> bridges, List<Stretch> unsurveyed) {

    /**
     * A cell of the road. {@link Role#CLEAR} is kept free (the headroom over the way, the bank cut
     * away), {@link Role#GROUND} is the land under the way, made up with soil where it falls short.
     */
    public record Cell(int x, int y, int z, Role role) {
    }

    /** Indexes of the centreline, {@code start} to {@code end} both included. */
    public record Stretch(int start, int end) {

        public int length() {
            return end - start + 1;
        }
    }

    /**
     * A stretch of water the road crosses: centreline indexes {@code start} to {@code end} both
     * included, and the height of the block the way is laid in on each bank ({@code fromY} before
     * the water, {@code toY} after it). Where the water reaches an end of the road there is no bank
     * on that side, and the height given is the water's surface: a deck laid just over it.
     */
    public record Bridge(int start, int end, int fromY, int toY) {

        public int length() {
            return end - start + 1;
        }
    }

    /** A cell made a block: its state as the game reads it, and how it is built. */
    public record Placed(int x, int y, int z, String state, Placement.Kind kind) {
    }

    /** A stretch of road as a grid whose cell (0, 0, 0) is the world's ({@code x}, {@code y}, {@code z}). */
    public record Drawn(Grid grid, int x, int y, int z) {
    }

    static final Comparator<Cell> ORDER = Comparator.comparingInt(Cell::y)
            .thenComparingInt(Cell::z)
            .thenComparingInt(Cell::x);

    public RoadDressing {
        cells = List.copyOf(cells);
        bridges = List.copyOf(bridges);
        unsurveyed = List.copyOf(unsurveyed);
    }

    /** The role of the world's cell, if the road has one there. */
    public Optional<Role> at(int x, int y, int z) {
        return cells.stream().filter(cell -> cell.x() == x && cell.y() == y && cell.z() == z).map(Cell::role).findFirst();
    }

    /** The cells of one role, in order. */
    public List<Cell> cells(Role role) {
        return cells.stream().filter(cell -> cell.role() == role).toList();
    }

    /**
     * The cells as blocks of {@code palette}: what it builds ({@link Placement.Kind#SOLID}, the lantern
     * {@link Placement.Kind#DETAIL}), what it clears ({@link Placement.Kind#AIR}) and where it makes
     * up the land ({@link Placement.Kind#FILL}, no state of its own).
     */
    public List<Placed> placed(Palette palette) {
        var placed = new ArrayList<Placed>(cells.size());
        for (var cell : cells) {
            var role = cell.role();
            var kind = role == Role.GROUND ? Placement.Kind.FILL
                    : !role.built() ? Placement.Kind.AIR
                    : role.detail() || role == Role.LANTERN ? Placement.Kind.DETAIL : Placement.Kind.SOLID;
            placed.add(new Placed(cell.x(), cell.y(), cell.z(), palette.state(role, Facing.NORTH), kind));
        }
        return placed;
    }

    /** How many of each block the road takes, in {@code palette}. */
    public Map<ResourceId, Long> bill(Palette palette) {
        var bill = new TreeMap<ResourceId, Long>();
        cells.stream().filter(cell -> cell.role().built()).forEach(cell -> bill.merge(palette.block(cell.role()), 1L, Long::sum));
        return bill;
    }

    /** The road in the smallest grid that holds it; a grid of one empty cell for a road of none. */
    public Drawn draw() {
        if (cells.isEmpty()) {
            return new Drawn(new Grid(1, 1, 1), 0, 0, 0);
        }
        int minX = cells.stream().mapToInt(Cell::x).min().orElseThrow();
        int minY = cells.stream().mapToInt(Cell::y).min().orElseThrow();
        int minZ = cells.stream().mapToInt(Cell::z).min().orElseThrow();
        int maxX = cells.stream().mapToInt(Cell::x).max().orElseThrow();
        int maxY = cells.stream().mapToInt(Cell::y).max().orElseThrow();
        int maxZ = cells.stream().mapToInt(Cell::z).max().orElseThrow();
        var grid = new Grid(maxX - minX + 1, maxY - minY + 1, maxZ - minZ + 1);
        for (var cell : cells) {
            grid.set(cell.x() - minX, cell.y() - minY, cell.z() - minZ, cell.role());
        }
        return new Drawn(grid, minX, minY, minZ);
    }
}
