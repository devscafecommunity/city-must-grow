package com.devscafe.citymustgrow.client.cartography;

import com.devscafe.citymustgrow.protocol.HandView;

/** The colours of the plan, on the map and on the ground: one per kind of zone and of lot. */
public final class HandPalette {

    private HandPalette() {
    }

    /** A zone's colour, opaque RGB. */
    public static int zone(HandView.ZoneKind kind) {
        return switch (kind) {
            case RESIDENTIAL -> 0x4FA3E0;
            case FARMLAND -> 0xE0C040;
            case WORKSHOP -> 0xB070D0;
            case KEEP_CLEAR -> 0xE05050;
        };
    }

    /** A lot's outline colour, opaque RGB. */
    public static int lot(HandView.LotKind kind) {
        return switch (kind) {
            case BUILT -> 0xD8D0C0;
            case UNDERWAY -> 0xFF8020;
            case PLOT -> 0xFFE040;
            case PROPOSED -> 0x40E0E0;
        };
    }

    public static final int ROAD = 0xC09060;
    public static final int PIN = 0xFFD700;
    /** Player feedback: a green edge was lost against grassy land; a light grey stands out from it. */
    public static final int EDGE = 0xE8E8E8;
    public static final int DOOMED = 0xFF3030;
    public static final int SELECTED = 0xFFFFFF;

    /** {@code rgb} with {@code alpha} (0 to 255). */
    public static int argb(int alpha, int rgb) {
        return (alpha & 0xFF) << 24 | rgb & 0xFFFFFF;
    }
}
