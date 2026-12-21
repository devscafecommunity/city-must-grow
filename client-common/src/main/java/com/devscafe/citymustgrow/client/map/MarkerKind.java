package com.devscafe.citymustgrow.client.map;

import java.util.Objects;

/**
 * A kind of thing on the kingdom's map (decision mapa-do-reino, «Grupos no mapa»): its look (icon
 * and colour), the layer that shows or hides it, how its name is shown and the order it is drawn
 * in (higher over lower). Villages, caravans, players, marks and missions are kinds; bandits, war
 * bands and armies will be kinds too, registered in {@link MarkerKinds}.
 *
 * @param id     its name ({@code village}, {@code quest/rivals}, {@code party/bandits}); its legend line is
 *               {@code citymustgrow.map.kind.<id with / as .>}
 * @param colour RGB, unless a marker brings its own (a kingdom's, a mark's)
 */
public record MarkerKind(String id, MapLayer layer, MarkerIcon icon, int colour, Plate plate, int order) {

    /** How a marker's name is shown on the map in hand (the minimap shows no names). */
    public enum Plate {
        /** Not at all: the tooltip says it. */
        NONE,
        /** Plain shadowed letters under it. */
        NAME,
        /** On a dark plate with a strip of its colour, as Mount &amp; Blade names its parties and towns. */
        BANNER
    }

    public MarkerKind {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(layer, "layer");
        Objects.requireNonNull(icon, "icon");
        Objects.requireNonNull(plate, "plate");
    }

    /** Its line in the legend. */
    public String langKey() {
        return "citymustgrow.map.kind." + id.replace('/', '.');
    }
}
