package com.devscafe.citymustgrow.core.structure;

import java.util.Objects;

/**
 * What a village asks of a generator: the kind of structure, the beds it must hold, the sizes the
 * land allows (walls and eaves included), the palette its stock affords, the most it may take of
 * any one material and the seed its choices follow.
 */
public record Brief(String type, int beds, int minWidth, int maxWidth, int minDepth, int maxDepth, String palette,
                    long maxPerMaterial, long seed) {

    public Brief {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(palette, "palette");
        if (beds < 0 || minWidth <= 0 || minDepth <= 0 || maxWidth < minWidth || maxDepth < minDepth) {
            throw new IllegalArgumentException("not a brief: " + beds + " beds, " + minWidth + ".." + maxWidth + " by "
                    + minDepth + ".." + maxDepth);
        }
    }

    /** A structure of exactly this size. */
    public static Brief sized(String type, int beds, int width, int depth, String palette, long maxPerMaterial, long seed) {
        return new Brief(type, beds, width, width, depth, depth, palette, maxPerMaterial, seed);
    }
}
