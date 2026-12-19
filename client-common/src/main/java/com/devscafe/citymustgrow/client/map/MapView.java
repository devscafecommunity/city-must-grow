package com.devscafe.citymustgrow.client.map;

/**
 * How the kingdom's map is looked at: the world point at the middle of the view, how many screen
 * pixels a block takes, and how far the map is turned (a minimap turned with the player keeps
 * "ahead" up). Converts world columns to screen points and back; pure arithmetic, the same for the
 * minimap in the corner and the map in hand.
 *
 * @param centerX  world x at the middle of the view
 * @param centerZ  world z at the middle of the view
 * @param scale    screen pixels per block (more is closer)
 * @param turn     radians the map is turned clockwise (0: north up)
 * @param screenX  screen x of the middle of the view
 * @param screenY  screen y of the middle of the view
 */
public record MapView(double centerX, double centerZ, double scale, double turn, double screenX, double screenY) {

    /** The closest the map comes: eight pixels a block. */
    public static final double MOST_SCALE = 8;
    /** The farthest: a pixel is sixteen blocks. */
    public static final double LEAST_SCALE = 1.0 / 16;

    public MapView {
        if (!(scale > 0)) {
            throw new IllegalArgumentException("a map needs a positive scale, not " + scale);
        }
    }

    /** North up. */
    public static MapView north(double centerX, double centerZ, double scale, double screenX, double screenY) {
        return new MapView(centerX, centerZ, scale, 0, screenX, screenY);
    }

    /** The screen point of the world column ({@code x}, {@code z}): {@code [sx, sy]}. */
    public double[] toScreen(double x, double z) {
        double dx = (x - centerX) * scale;
        double dz = (z - centerZ) * scale;
        double cos = Math.cos(turn);
        double sin = Math.sin(turn);
        return new double[] {screenX + dx * cos - dz * sin, screenY + dx * sin + dz * cos};
    }

    /** The world column under the screen point ({@code sx}, {@code sy}): {@code [x, z]}. */
    public double[] toWorld(double sx, double sy) {
        double dx = sx - screenX;
        double dy = sy - screenY;
        double cos = Math.cos(-turn);
        double sin = Math.sin(-turn);
        return new double[] {centerX + (dx * cos - dy * sin) / scale, centerZ + (dx * sin + dy * cos) / scale};
    }

    /** Closer by {@code factor} (above 1) or farther (below), within the map's bounds. */
    public MapView zoomed(double factor) {
        return new MapView(centerX, centerZ, Math.clamp(scale * factor, LEAST_SCALE, MOST_SCALE), turn, screenX, screenY);
    }

    /** Dragged by a screen offset: the world under the pointer follows it. */
    public MapView panned(double dx, double dy) {
        var from = toWorld(screenX, screenY);
        var to = toWorld(screenX - dx, screenY - dy);
        return new MapView(centerX + (to[0] - from[0]), centerZ + (to[1] - from[1]), scale, turn, screenX, screenY);
    }

    /** The same view centred on another point. */
    public MapView centredOn(double x, double z) {
        return new MapView(x, z, scale, turn, screenX, screenY);
    }

    /** How many blocks from the middle the view reaches at most for a screen box of {@code width} × {@code height}. */
    public double reach(double width, double height) {
        return Math.hypot(width, height) / 2 / scale;
    }
}
