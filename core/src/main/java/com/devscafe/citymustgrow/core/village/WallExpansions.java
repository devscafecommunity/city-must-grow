package com.devscafe.citymustgrow.core.village;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.List;

/**
 * Where the player wants the village's wall to reach (RP.3). A mark is a one-block plot
 * ({@link Plots}) in the village's plan: it keeps buildings off the spot, no path leads to it,
 * and, since the wall is drawn round every lot, the wall moves out to take it in. The builder then
 * takes the old stretch down (its blocks back to stock) and raises the new one.
 */
public final class WallExpansions {

    /** The building the marks are plots of; none is ever built. */
    public static final ResourceId EXPANSION = ResourceId.parse("citymustgrow:expansion");
    /** The plots the marks are recorded under. */
    public static final ResourceId MARK = Plots.of(EXPANSION);
    /** A village keeps at most this many marks. */
    public static final int MAX_MARKS = 16;
    /** A mark this far from the village center is not this village's (or the wall would never end). */
    public static final int MAX_REACH = 96;

    public enum Outcome { MARKED, TOO_FAR, TOO_MANY, ON_A_LOT }

    private WallExpansions() {
    }

    /** Marks {@code spot} for the wall to take in. */
    public static Outcome mark(Village village, Position spot) {
        if (spot.horizontalDistanceSquared(village.site().center()) > (long) MAX_REACH * MAX_REACH) {
            return Outcome.TOO_FAR;
        }
        if (marks(village).size() >= MAX_MARKS) {
            return Outcome.TOO_MANY;
        }
        var mark = new Lot(MARK, spot, 1, 1);
        if (village.plan().lots().stream().anyMatch(lot -> lot.overlaps(mark, 0))) {
            return Outcome.ON_A_LOT;
        }
        village.plan().add(mark);
        return Outcome.MARKED;
    }

    public static List<Lot> marks(Village village) {
        return village.plan().lots().stream().filter(lot -> lot.building().equals(MARK)).toList();
    }

    /** Takes every mark away (the wall draws back to the village); how many there were. */
    public static int clear(Village village) {
        var marks = marks(village);
        marks.forEach(village.plan()::remove);
        return marks.size();
    }
}
