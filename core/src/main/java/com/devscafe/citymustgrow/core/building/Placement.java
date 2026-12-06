package com.devscafe.citymustgrow.core.building;

/**
 * One step of a blueprint, at blueprint coordinates. {@code state} indexes the blueprint's
 * palette (opaque to the core); {@link Kind#FILL} and {@link Kind#FOUNDATION} steps level the
 * ground under the lot instead.
 */
public record Placement(int x, int y, int z, int state, Kind kind) {

    public enum Kind {
        /** Make room: only natural blocks and plants are cleared. */
        AIR,
        /** The building's body: floors, walls, roof. */
        SOLID,
        /**
         * What goes in once the body stands (R2.7): doors, beds, torches, lanterns, furniture, anything
         * with a block entity or that hangs on something. Built and paid for like {@link #SOLID}.
         */
        DETAIL,
        /** Fill a hole under the lot with soil (y < 0). */
        FILL,
        /** Fill a hole under the lot's edge with stone (y < 0, R2.3): it holds the soil and the water back. */
        FOUNDATION;

        /** Whether the step puts a block of the blueprint's palette in place (paid for in its bill). */
        public boolean builds() {
            return this == SOLID || this == DETAIL;
        }

        /** Whether the step levels the ground under the lot. */
        public boolean levels() {
            return this == FILL || this == FOUNDATION;
        }
    }

    public static final int NO_STATE = -1;
}
