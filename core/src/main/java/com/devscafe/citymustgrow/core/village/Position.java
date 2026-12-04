package com.devscafe.citymustgrow.core.village;

import java.util.Comparator;

/** Block position in a dimension, without any Minecraft dependency. */
public record Position(int x, int y, int z) implements Comparable<Position> {

    public static final Position ORIGIN = new Position(0, 0, 0);

    private static final Comparator<Position> ORDER = Comparator.comparingInt(Position::x)
            .thenComparingInt(Position::z)
            .thenComparingInt(Position::y);

    public long horizontalDistanceSquared(Position other) {
        long dx = (long) x - other.x;
        long dz = (long) z - other.z;
        return dx * dx + dz * dz;
    }

    public long distanceSquared(Position other) {
        long dy = (long) y - other.y;
        return horizontalDistanceSquared(other) + dy * dy;
    }

    /** Stable 64-bit key, used to derive deterministic identities from positions. */
    public long seedKey() {
        return ((long) x << 38) ^ ((long) z << 12) ^ (y & 0xFFFL);
    }

    @Override
    public int compareTo(Position other) {
        return ORDER.compare(this, other);
    }
}
