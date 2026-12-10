package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.core.building.Facing;

/**
 * A place in a structure that means something to those who use it: the door (its lower half, its
 * facing the way out), a bed (its foot, its facing towards its head), a light, a lookout (where
 * one stands to keep watch, its facing the way one looks out; it must be walked to from the land),
 * a store one opens (a barrel in a storehouse).
 */
public record Anchor(Kind kind, int x, int y, int z, Facing facing) {

    public enum Kind {
        ENTRANCE,
        BED,
        LIGHT,
        LOOKOUT,
        STORAGE,
    }

    /** The same anchor in a structure with x and z swapped. */
    Anchor transposed() {
        return new Anchor(kind, z, y, x, Grid.transposed(facing));
    }
}
