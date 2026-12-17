package com.devscafe.citymustgrow.ui.layout;

/** Where a child sits across its parent's axis, or where the children sit along it when there is room left. */
public enum Align {
    START, CENTER, END,
    /** Across: the child takes the whole of it. Along: like {@link #START}. */
    STRETCH,
    /** Along: the room left goes between the children. Across: like {@link #START}. */
    BETWEEN
}
