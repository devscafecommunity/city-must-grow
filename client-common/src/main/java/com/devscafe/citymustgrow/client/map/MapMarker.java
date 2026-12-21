package com.devscafe.citymustgrow.client.map;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.network.chat.Component;

/**
 * Something on the kingdom's map: of which kind, which one ({@code key}: what a selection holds,
 * shared by every marker of one mission), where it is in the world, its name and the lines its
 * tooltip and card show, and where a march to it heads.
 *
 * @param tint  its own colour (RGB), or -1 for its kind's
 * @param dx    pixels it is drawn right of its place (several missions over one village, side by side)
 * @param dy    pixels it is drawn below its place (negative: raised over a village's own mark)
 * @param march where marching to it goes; empty when it cannot be marched to
 */
public record MapMarker(MarkerKind kind, String key, double x, double z, Component label, List<Component> details, int tint,
                        int dx, int dy, Optional<KingdomMapState.Destination> march) {

    public static final int OWN_COLOUR = -1;

    public MapMarker {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(label, "label");
        details = List.copyOf(details);
        Objects.requireNonNull(march, "march");
    }

    /** Its colour, ARGB. */
    public int colour() {
        return 0xFF000000 | (tint == OWN_COLOUR ? kind.colour() : tint);
    }

    /** Its name, then its details: its tooltip. */
    public List<Component> tooltip() {
        var lines = new java.util.ArrayList<Component>();
        if (!label.getString().isEmpty()) {
            lines.add(label);
        }
        lines.addAll(details);
        return lines;
    }
}
