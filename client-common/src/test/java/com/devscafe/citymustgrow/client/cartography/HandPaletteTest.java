package com.devscafe.citymustgrow.client.cartography;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * Player feedback: the land's edge on the Cartographer's Hand map was drawn in a green
 * ({@link HandPalette#EDGE}) too close to the grass tint the explored map paints common land with,
 * so the grid was lost over it. The edge's colour must read apart from grassy land at a glance.
 */
class HandPaletteTest {

    /** A grassy column's usual tint on the explored map (a plains grass green, roughly). */
    private static final int GRASS_GREEN = 0x79C05A;
    /** Below this RGB distance two colours are too alike to tell apart on a single map pixel. */
    private static final double MIN_CONTRAST = 140;

    @Test
    void the_edge_stands_out_from_grassy_land() {
        assertThat(distance(HandPalette.EDGE, GRASS_GREEN)).isGreaterThan(MIN_CONTRAST);
    }

    private static double distance(int a, int b) {
        int dr = ((a >> 16) & 0xFF) - ((b >> 16) & 0xFF);
        int dg = ((a >> 8) & 0xFF) - ((b >> 8) & 0xFF);
        int db = (a & 0xFF) - (b & 0xFF);
        return Math.sqrt((double) (dr * dr + dg * dg + db * db));
    }
}
