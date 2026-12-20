package com.devscafe.citymustgrow.core.structure;

/** Something wrong with a structure's cells, where, and for whom (empty when it is wrong for all). */
public record Flaw(Kind kind, int x, int y, int z, String agent) {

    public enum Kind {
        /** A block hangs in the air, or a door, a bed or a light has nothing under it. */
        UNSUPPORTED,
        /** No way from the door to a bed. */
        NO_PATH,
        /** A place someone stands in, on the ground or walked into, with no way out. */
        TRAPPED,
        /** Not enough room to stand somewhere on the floor. */
        LOW_CEILING,
        /** The weather gets in by somewhere else than a door. */
        LEAK,
        /** A door without one of its halves. */
        BROKEN_DOOR,
        /** A bed without one of its halves, or with its halves at odds. */
        BROKEN_BED,
        /** A sloped roof ends flush with the wall under it: no eave or verge past the wall's face. */
        FLUSH_ROOF
    }

    @Override
    public String toString() {
        return kind + " at " + x + " " + y + " " + z + (agent.isEmpty() ? "" : " for the " + agent);
    }
}
