package com.devscafe.citymustgrow.core.cartography;

/**
 * A stretch of the village's land the governor keeps for one {@link ZoneKind}: the columns from
 * ({@code minX}, {@code minZ}) to ({@code maxX}, {@code maxZ}), both corners inside.
 */
public record Zone(ZoneKind kind, int minX, int minZ, int maxX, int maxZ) {

    /** No zone is longer than this on a side: a village's land is a few dozen blocks across. */
    public static final int MAX_SIDE = 96;
    /** No zone is narrower than this: a strip of one column is a slip of the hand. */
    public static final int MIN_SIDE = 3;

    public Zone {
        if (kind == null) {
            throw new IllegalArgumentException("a zone needs a kind");
        }
        if (minX > maxX || minZ > maxZ) {
            throw new IllegalArgumentException("corners the wrong way round: " + minX + "," + minZ + " " + maxX + "," + maxZ);
        }
    }

    /** The zone between two corners given in any order. */
    public static Zone between(ZoneKind kind, int x1, int z1, int x2, int z2) {
        return new Zone(kind, Math.min(x1, x2), Math.min(z1, z2), Math.max(x1, x2), Math.max(z1, z2));
    }

    public int width() {
        return maxX - minX + 1;
    }

    public int depth() {
        return maxZ - minZ + 1;
    }

    public boolean contains(int x, int z) {
        return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
    }

    /** Whether the zone shares a column with the box from ({@code x0}, {@code z0}) to ({@code x1}, {@code z1}). */
    public boolean overlaps(int x0, int z0, int x1, int z1) {
        return x0 <= maxX && x1 >= minX && z0 <= maxZ && z1 >= minZ;
    }

    public boolean overlaps(Zone other) {
        return overlaps(other.minX, other.minZ, other.maxX, other.maxZ);
    }
}
