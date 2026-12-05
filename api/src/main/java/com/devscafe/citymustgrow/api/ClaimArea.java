package com.devscafe.citymustgrow.api;

/** A box of blocks (both corners inclusive) in a dimension, e.g. {@code minecraft:overworld}. */
public record ClaimArea(String dimension, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {

    public ClaimArea {
        if (maxX < minX || maxY < minY || maxZ < minZ) {
            throw new IllegalArgumentException("a claim area needs min <= max on every axis");
        }
    }

    /** A single block. */
    public static ClaimArea block(String dimension, int x, int y, int z) {
        return new ClaimArea(dimension, x, y, z, x, y, z);
    }
}
