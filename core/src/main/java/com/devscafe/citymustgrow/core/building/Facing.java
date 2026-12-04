package com.devscafe.citymustgrow.core.building;

/** Horizontal directions, with Minecraft's axes: north is -z, east is +x. */
public enum Facing {
    NORTH(0, -1), EAST(1, 0), SOUTH(0, 1), WEST(-1, 0);

    private final int dx;
    private final int dz;

    Facing(int dx, int dz) {
        this.dx = dx;
        this.dz = dz;
    }

    public int dx() {
        return dx;
    }

    public int dz() {
        return dz;
    }

    /** Turned {@code quarterTurns} times clockwise, seen from above. */
    public Facing rotated(int quarterTurns) {
        return values()[Math.floorMod(ordinal() + quarterTurns, 4)];
    }
}
