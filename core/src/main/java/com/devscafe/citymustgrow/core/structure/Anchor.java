package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.core.building.Facing;

/**
 * A place in a structure that means something to those who use it: the door (its lower half, its
 * facing the way out), a bed (its foot, its facing towards its head), a light; in a garrison, where
 * its guards gather ({@link Kind#MUSTER}) and where one keeps watch ({@link Kind#WATCH}).
 */
public record Anchor(Kind kind, int x, int y, int z, Facing facing) {

    public enum Kind {
        ENTRANCE,
        BED,
        LIGHT,
        /** Where a squad gathers before it moves out: open ground in a garrison's yard, its facing towards the barracks. */
        MUSTER,
        /** Where a guard stands watch: a lookout's platform, its facing the way it looks out. */
        WATCH
    }

    /** The same anchor in a structure with x and z swapped. */
    Anchor transposed() {
        return new Anchor(kind, z, y, x, Grid.transposed(facing));
    }
}
