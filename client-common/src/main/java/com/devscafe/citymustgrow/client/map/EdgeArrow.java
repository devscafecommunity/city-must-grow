package com.devscafe.citymustgrow.client.map;

import java.util.Optional;

/**
 * An arrow on the rim of the minimap pointing at what lies beyond it (the mission followed): where
 * the line from the middle to it leaves the box, kept {@code inset} pixels in, and which way it
 * points. Nothing when it is inside the box.
 */
public final class EdgeArrow {

    /** Where the arrow stands and the way it points (radians, 0 to the right, clockwise). */
    public record Arrow(double x, double y, double angle) {
    }

    private EdgeArrow() {
    }

    /** The arrow for the screen point ({@code tx}, {@code ty}) in the box, if it is outside it. */
    public static Optional<Arrow> towards(double tx, double ty, double left, double top, double width, double height, double inset) {
        double cx = left + width / 2;
        double cy = top + height / 2;
        double halfW = width / 2 - inset;
        double halfH = height / 2 - inset;
        double dx = tx - cx;
        double dy = ty - cy;
        if (Math.abs(dx) <= halfW && Math.abs(dy) <= halfH) {
            return Optional.empty();
        }
        // Shrink the line to the inset box: the side it meets first.
        double t = Math.min(dx == 0 ? Double.MAX_VALUE : halfW / Math.abs(dx), dy == 0 ? Double.MAX_VALUE : halfH / Math.abs(dy));
        return Optional.of(new Arrow(cx + dx * t, cy + dy * t, Math.atan2(dy, dx)));
    }
}
