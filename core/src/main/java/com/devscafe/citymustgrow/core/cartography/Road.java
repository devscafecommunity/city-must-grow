package com.devscafe.citymustgrow.core.cartography;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayList;
import java.util.List;

/**
 * A road the governor drew between two points: three columns wide along the straight line from
 * {@code from} to {@code to}. {@code laid} counts the columns of {@link #columns()} the village has
 * already gone over (laid, or left where the ground would not take a path).
 */
public record Road(Position from, Position to, int laid) {

    /** The longest road one stroke may draw. */
    public static final int MAX_LENGTH = 128;
    /** A road this short is a click, not a road. */
    public static final int MIN_LENGTH = 3;
    /** Columns on each side of the line. */
    public static final int HALF_WIDTH = 1;

    public Road {
        if (from == null || to == null) {
            throw new IllegalArgumentException("a road needs two ends");
        }
        laid = Math.max(0, laid);
    }

    public static Road between(Position from, Position to) {
        return new Road(from, to, 0);
    }

    /** How long the road is along its line, in columns. */
    public int length() {
        return Math.max(Math.abs(to.x() - from.x()), Math.abs(to.z() - from.z())) + 1;
    }

    /**
     * The columns of the road, in the order they are laid: along the line from {@code from} to
     * {@code to} (each step of the line with the columns beside it), y that of {@code from}.
     */
    public List<Position> columns() {
        int dx = to.x() - from.x();
        int dz = to.z() - from.z();
        int steps = Math.max(Math.abs(dx), Math.abs(dz));
        boolean alongX = Math.abs(dx) >= Math.abs(dz);
        var columns = new ArrayList<Position>();
        var seen = new java.util.TreeSet<Position>();
        for (int i = 0; i <= steps; i++) {
            int x = from.x() + (steps == 0 ? 0 : Math.round((float) dx * i / steps));
            int z = from.z() + (steps == 0 ? 0 : Math.round((float) dz * i / steps));
            for (int side = -HALF_WIDTH; side <= HALF_WIDTH; side++) {
                var column = alongX ? new Position(x, from.y(), z + side) : new Position(x + side, from.y(), z);
                if (seen.add(column)) {
                    columns.add(column);
                }
            }
        }
        return List.copyOf(columns);
    }


    /** Whether every column has been gone over. */
    public boolean done() {
        return laid >= columns().size();
    }

    /** The road with {@code more} columns gone over. */
    public Road advanced(int more) {
        return new Road(from, to, Math.min(columns().size(), laid + more));
    }
}
