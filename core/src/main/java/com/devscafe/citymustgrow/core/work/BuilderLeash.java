package com.devscafe.citymustgrow.core.work;

import com.devscafe.citymustgrow.core.village.Land;

/**
 * How far the village's builder may be from the center before it counts as lost and is brought
 * back. It must hold everything the builder may be sent to: buildings anywhere on the village's
 * land ({@link Land#MAX_REACH}), and the lamp posts and the wall round it. Third playtest: the leash
 * was 64 blocks, the spotter had marked lamp posts 72 to 80 blocks out, and the builder walking to
 * them was brought back to the center at every step; the lamps coming before the wall, no wall
 * column was ever laid either.
 */
public final class BuilderLeash {

    /** Blocks from the center. */
    public static final int LENGTH = Land.MAX_REACH + 64;

    private BuilderLeash() {
    }

    /**
     * Whether a builder this far from the center (squared, in blocks) is brought back to it: only
     * one past the leash that is not in the middle of a task. A builder at work is where its work
     * is, however far.
     */
    public static boolean strayed(double distanceSquared, boolean atWork) {
        return !atWork && distanceSquared > (double) LENGTH * LENGTH;
    }
}
