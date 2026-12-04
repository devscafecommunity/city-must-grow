package com.devscafe.citymustgrow.core.building;

/**
 * One step of a blueprint, at blueprint coordinates. {@code state} indexes the blueprint's
 * palette (opaque to the core); {@link Kind#FILL} steps level the ground under the lot instead.
 */
public record Placement(int x, int y, int z, int state, Kind kind) {

    public enum Kind {
        /** Make room: only natural blocks and plants are cleared. */
        AIR,
        SOLID,
        /** Fill a hole under the lot with soil (y < 0). */
        FILL
    }

    public static final int NO_STATE = -1;
}
