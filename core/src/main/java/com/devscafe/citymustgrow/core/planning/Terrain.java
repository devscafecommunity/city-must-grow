package com.devscafe.citymustgrow.core.planning;

/** Port: the ground around a village, column by column. */
public interface Terrain {

    enum Surface {
        /** Natural ground (soil, sand, stone, snow): may be built on. */
        BUILDABLE,
        WATER,
        /** Never built on, and no lot is planned within {@link LotPlanner#LAVA_REACH} of it (R2.3). */
        LAVA,
        /** A village path or road: walked on, never built on; lots beside one are preferred (R2.4). */
        WAY,
        /** Something built, a tree, unloaded: never built on. */
        BLOCKED
    }

    /** {@code groundY} is the y of the top ground block of the column. */
    record Column(int groundY, Surface surface) {
    }

    Column column(int x, int z);
}
