package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.core.building.Facing;

/**
 * A place in a structure that means something to those who use it: the door (its lower half, its
 * facing the way out), a bed (its foot, its facing towards its head), a light, a lookout (where
 * one stands to keep watch, its facing the way one looks out; it must be walked to from the land),
 * a store one opens (a barrel in a storehouse); in a garrison, where its guards gather
 * ({@link Kind#MUSTER}); in a workshop, the trade's workstation ({@link Kind#WORKSTATION}).
 */
public record Anchor(Kind kind, int x, int y, int z, Facing facing) {

    public enum Kind {
        ENTRANCE,
        BED,
        LIGHT,
        LOOKOUT,
        STORAGE,
        /** Where a squad gathers before it moves out: open ground in a garrison's yard, its facing towards the barracks. */
        MUSTER,
        /** A workshop's workstation, its facing the way into the room from it: the trade's job site. */
        WORKSTATION,
        /**
         * Where a craftsman stands to work at something of its workshop other than its workstation
         * (the anvil, the targets, the stone stacks): a place to stand on, its facing the way it works.
         */
        WORK_SPOT,
    }

    /** The same anchor in a structure with x and z swapped. */
    Anchor transposed() {
        return new Anchor(kind, z, y, x, Grid.transposed(facing));
    }
}
