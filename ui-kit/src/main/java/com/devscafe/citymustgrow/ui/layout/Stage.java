package com.devscafe.citymustgrow.ui.layout;

/**
 * How big a 3D figure is drawn in its box (decision ui-kit §figuras): as big as the box allows
 * with a margin all round, its whole height in sight and its widest turn too (a horse seen from the
 * side), so turning it never cuts it. Pure arithmetic, tested without the game.
 */
public final class Stage {

    /** Pixels kept free round the figure. */
    public static final int MARGIN = 4;

    private Stage() {
    }

    /**
     * How a figure is drawn.
     *
     * @param scale pixels per block; {@code 0}: nothing to draw
     * @param lift  blocks the figure is raised by so its middle stands on the box's middle
     */
    public record Fit(float scale, float lift) {

        public static final Fit NONE = new Fit(0, 0);

        /** Whether there is anything to draw. */
        public boolean shown() {
            return scale > 0;
        }
    }

    /**
     * The fit of a figure {@code height} blocks tall and at most {@code width} wide however it is
     * turned, in a box of {@code boxWidth} by {@code boxHeight} pixels.
     */
    public static Fit fit(int boxWidth, int boxHeight, float height, float width) {
        float room = Math.min(boxWidth, boxHeight) - 2f * MARGIN;
        if (room <= 0 || height <= 0 || width <= 0) {
            return Fit.NONE;
        }
        float scale = Math.min((boxHeight - 2f * MARGIN) / height, (boxWidth - 2f * MARGIN) / width);
        return new Fit(scale, height / 2);
    }
}
