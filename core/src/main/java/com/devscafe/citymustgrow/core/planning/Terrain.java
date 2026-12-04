package com.devscafe.citymustgrow.core.planning;

/** Port: the ground around a village, column by column. */
public interface Terrain {

    enum Surface {
        /** Natural ground (soil, sand, stone, snow): may be built on. */
        BUILDABLE,
        WATER,
        /** Lava, something built, a tree, unloaded: never built on. */
        BLOCKED
    }

    /** {@code groundY} is the y of the top ground block of the column. */
    record Column(int groundY, Surface surface) {
    }

    Column column(int x, int z);
}
