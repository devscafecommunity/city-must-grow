package com.devscafe.citymustgrow.core.village;

/**
 * Where the cartographer prefers a kind of building (playtest RP.5), besides the rules every lot
 * keeps (flat, dry, free, walkable to and from):
 * <ul>
 *   <li>{@link #CENTER}: as close to the plaza as there is room (houses, storehouse, market, well);</li>
 *   <li>{@link #WATER}: by water, for irrigation (farms), else as {@link #CENTER};</li>
 *   <li>{@link #EDGE}: on the edge of the built village, past its outermost lot (watchtowers).</li>
 * </ul>
 */
public enum Placement {
    CENTER,
    WATER,
    EDGE
}
