package com.devscafe.citymustgrow.core.structure;

import java.util.Objects;

/**
 * A column of a road's centreline, as the world has it: where it is, the height {@code y} of its
 * top block, and what that top is. The road planner's own idea of the ground (buildings, trees,
 * lava) stays with the planner; here only what the dressing needs is kept, so the structure
 * package never reads the network's types.
 */
public record RoadColumn(int x, int z, int y, Ground ground) {

    /** What the top of a centreline column is, for the dressing. */
    public enum Ground {
        /** Land of any kind: the road is laid on it, cutting or making it up to an even slope. */
        LAND,
        /** Water: nothing is laid; the stretch is reported for a bridge. */
        WATER,
        /** Not surveyed (the chunk was not loaded): nothing is laid; {@code y} means nothing. */
        UNKNOWN
    }

    public RoadColumn {
        Objects.requireNonNull(ground, "ground");
    }

    public static RoadColumn land(int x, int z, int y) {
        return new RoadColumn(x, z, y, Ground.LAND);
    }

    /** {@code y} is the height of the water's surface block. */
    public static RoadColumn water(int x, int z, int y) {
        return new RoadColumn(x, z, y, Ground.WATER);
    }
}
