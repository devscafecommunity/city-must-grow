package com.devscafe.citymustgrow.client.map;

import java.util.List;

/**
 * Frames a set of world points in a box of the screen: the middle of what they span and the
 * farthest zoom step that shows them all with a margin, never closer than one pixel a block (a
 * single point is not drawn at eight pixels a block). The map opens framed on the player and what
 * matters round them, and the "fit" button frames everything on the map.
 */
public final class MapFraming {

    /** Pixels kept free round what is framed. */
    static final int MARGIN = 24;
    /** The closest a framing comes. */
    static final double CLOSEST = 2;

    /** Where to look and how close. */
    public record Frame(double centerX, double centerZ, double scale) {
    }

    private MapFraming() {
    }

    /** Frames {@code points} ({@code [x, z]} each) in a box {@code width} × {@code height}; none frames the origin. */
    public static Frame fit(List<double[]> points, double width, double height) {
        if (points.isEmpty()) {
            return new Frame(0, 0, 1);
        }
        double minX = points.stream().mapToDouble(point -> point[0]).min().orElseThrow();
        double maxX = points.stream().mapToDouble(point -> point[0]).max().orElseThrow();
        double minZ = points.stream().mapToDouble(point -> point[1]).min().orElseThrow();
        double maxZ = points.stream().mapToDouble(point -> point[1]).max().orElseThrow();
        double roomX = Math.max(1, width - MARGIN * 2);
        double roomZ = Math.max(1, height - MARGIN * 2);
        // The scale that fits the wider side, snapped down to a step.
        double scale = Math.min(MapZoom.fitting(maxX - minX, roomX, CLOSEST), MapZoom.fitting(maxZ - minZ, roomZ, CLOSEST));
        return new Frame((minX + maxX) / 2, (minZ + maxZ) / 2, scale);
    }
}
