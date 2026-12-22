package com.devscafe.citymustgrow.common.worldgen;

import com.devscafe.citymustgrow.core.village.SiteSurvey;
import java.util.OptionalInt;

/**
 * Where a founding hall is seated, from the ground the generator gives at a few points of its
 * footprint: on the mean of their tops, as the game seats its own structures, and the terrain is
 * then fitted round it ({@code beard_thin}) — dug down where the land is higher, filled where it is
 * lower.
 *
 * <p>The game fills with water whatever is dug below the sea, so a hall seated at the sea or under it
 * stands in a moat its people cannot leave: that place is refused, as is one in water, and a slope
 * so steep the hall would sit in a pit.
 */
final class Seat {

    /** The most the tops may differ across the footprint. */
    static final int STEEPEST = 6;

    private Seat() {
    }

    /**
     * The y of the hall's floor over ground whose tops (the highest solid block of each point) are
     * {@code tops}; empty if any point is in water, the floor would not stand clear above the sea at
     * {@code seaLevel} (water fills what lies below it), or the land is too steep.
     */
    static OptionalInt of(int[] tops, boolean wet, int seaLevel) {
        if (why(tops, wet, seaLevel) != SiteSurvey.Refusal.NONE) {
            return OptionalInt.empty();
        }
        int sum = 0;
        for (int top : tops) {
            sum += top;
        }
        return OptionalInt.of(Math.round(sum / (float) tops.length));
    }

    /** Why a hall cannot be seated over {@code tops} ({@code NONE}: it can). */
    static SiteSurvey.Refusal why(int[] tops, boolean wet, int seaLevel) {
        if (wet || tops.length == 0) {
            return SiteSurvey.Refusal.WATER;
        }
        int sum = 0;
        int lowest = Integer.MAX_VALUE;
        int highest = Integer.MIN_VALUE;
        for (int top : tops) {
            sum += top;
            lowest = Math.min(lowest, top);
            highest = Math.max(highest, top);
        }
        if (Math.round(sum / (float) tops.length) < seaLevel) {
            return SiteSurvey.Refusal.BELOW_SEA;
        }
        return highest - lowest > STEEPEST ? SiteSurvey.Refusal.STEEP : SiteSurvey.Refusal.NONE;
    }
}
