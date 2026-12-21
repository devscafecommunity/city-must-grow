package com.devscafe.citymustgrow.core.cartography;

/** What the governor keeps a stretch of the village's land for. */
public enum ZoneKind {
    /** Houses. */
    RESIDENTIAL,
    /** Fields and the farms that work them. */
    FARMLAND,
    /** Workshops, the market, the storehouse, the inn. */
    WORKSHOP,
    /** Nothing is built there: a square, a view, a field the governor wants left alone. */
    KEEP_CLEAR;

    /**
     * Whether a building for {@code use} may stand on land of this kind: a building for the whole
     * village ({@link Use#CIVIC}) anywhere but land kept clear, any other only on land of its own kind.
     */
    public boolean admits(Use use) {
        if (this == KEEP_CLEAR) {
            return false;
        }
        return use == Use.CIVIC || use.name().equals(name());
    }
}
