package com.devscafe.citymustgrow.core.structure;

import java.util.Objects;

/**
 * What a village asks of a generator: the kind of structure, its floors, the beds it must hold, the
 * sizes the land allows (walls and eaves included), the palette it is built in, the most it may
 * take of any one material and the seed its choices follow.
 */
public record Brief(String type, int floors, int beds, int minWidth, int maxWidth, int minDepth, int maxDepth,
                    String palette, long maxPerMaterial, long seed) {

    public Brief {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(palette, "palette");
        if (floors < 1 || beds < 0 || minWidth <= 0 || minDepth <= 0 || maxWidth < minWidth || maxDepth < minDepth) {
            throw new IllegalArgumentException("not a brief: " + floors + " floors, " + beds + " beds, " + minWidth + ".."
                    + maxWidth + " by " + minDepth + ".." + maxDepth);
        }
    }

    /** A structure of one floor. */
    public Brief(String type, int beds, int minWidth, int maxWidth, int minDepth, int maxDepth, String palette,
                 long maxPerMaterial, long seed) {
        this(type, 1, beds, minWidth, maxWidth, minDepth, maxDepth, palette, maxPerMaterial, seed);
    }

    /** A structure of one floor and exactly this size. */
    public static Brief sized(String type, int beds, int width, int depth, String palette, long maxPerMaterial, long seed) {
        return new Brief(type, 1, beds, width, width, depth, depth, palette, maxPerMaterial, seed);
    }
}
