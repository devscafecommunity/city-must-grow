package com.devscafe.citymustgrow.client.map;

import java.util.ArrayList;
import java.util.List;

/**
 * The legend of the kingdom's map: every kind of marker by its look and name, then what is drawn
 * as land or lines rather than markers (the land explored, the kingdoms' lands, the roads, the
 * march). A kind registered later (bandits, an army) is in it by itself.
 */
public final class MapLegend {

    /** A line of the legend: its icon, in its colour (ARGB), and the lang key of its words. */
    public record Entry(MarkerIcon icon, int colour, String key) {
    }

    /** What is not a marker, and is drawn as land or lines. */
    private static final List<MapLayer> DRAWN = List.of(MapLayer.TERRAIN, MapLayer.REALMS, MapLayer.ROADS, MapLayer.ROUTE);

    private MapLegend() {
    }

    public static List<Entry> entries() {
        var entries = new ArrayList<Entry>();
        MarkerKinds.all().forEach(kind -> entries.add(new Entry(kind.icon(), 0xFF000000 | kind.colour(), kind.langKey())));
        DRAWN.forEach(layer -> entries.add(new Entry(layer.icon(), MapIcons.layerColour(layer), "citymustgrow.map.layer." + layer.key())));
        return entries;
    }
}
