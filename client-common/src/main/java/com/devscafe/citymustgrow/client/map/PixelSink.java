package com.devscafe.citymustgrow.client.map;

/**
 * Where a map icon is drawn, a rectangle of colour at a time: the game's GUI for the map and the
 * minimap, a kit canvas for the legend and the layer toggles, a recording in a test.
 */
@FunctionalInterface
public interface PixelSink {

    /** A rectangle of colour (ARGB), its top left at ({@code x}, {@code y}). */
    void fill(int x, int y, int width, int height, int argb);
}
