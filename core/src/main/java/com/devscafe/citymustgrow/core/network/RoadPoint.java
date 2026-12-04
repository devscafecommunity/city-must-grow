package com.devscafe.citymustgrow.core.network;

/** A column of the world (x, z): roads are stored flat and laid on whatever ground is there. */
public record RoadPoint(int x, int z) {

    public long distanceSquared(RoadPoint other) {
        long dx = (long) x - other.x;
        long dz = (long) z - other.z;
        return dx * dx + dz * dz;
    }
}
