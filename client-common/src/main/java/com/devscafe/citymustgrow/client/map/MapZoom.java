package com.devscafe.citymustgrow.client.map;

/**
 * The steps the kingdom's map zooms by, from a pixel for sixteen blocks to eight pixels a block,
 * each twice the last: the wheel and the buttons go one step at a time, and the level is shown as
 * a share of one pixel a block ({@code 25%}, {@code 400%}).
 */
public final class MapZoom {

    /** Pixels per block, farthest first. */
    static final double[] STEPS = {1.0 / 16, 1.0 / 8, 1.0 / 4, 1.0 / 2, 1, 2, 4, 8};

    private MapZoom() {
    }

    /** The step nearest {@code scale}. */
    static int step(double scale) {
        int best = 0;
        for (int i = 1; i < STEPS.length; i++) {
            if (Math.abs(Math.log(STEPS[i] / scale)) < Math.abs(Math.log(STEPS[best] / scale))) {
                best = i;
            }
        }
        return best;
    }

    /** One step closer ({@code steps} above 0) or farther (below), within the steps. */
    public static double by(double scale, int steps) {
        return STEPS[Math.clamp(step(scale) + steps, 0, STEPS.length - 1)];
    }

    /** The farthest step at which {@code reach} blocks fit in {@code pixels}, never closer than {@code closest}. */
    public static double fitting(double reach, double pixels, double closest) {
        double best = STEPS[0];
        for (double step : STEPS) {
            if (step <= closest && reach * step <= pixels) {
                best = step;
            }
        }
        return best;
    }

    public static boolean closest(double scale) {
        return step(scale) == STEPS.length - 1;
    }

    public static boolean farthest(double scale) {
        return step(scale) == 0;
    }

    /** The level in words: a share of one pixel a block. */
    public static String label(double scale) {
        double percent = STEPS[step(scale)] * 100;
        return (percent < 10 ? String.format(java.util.Locale.ROOT, "%.1f", percent) : Long.toString(Math.round(percent))) + "%";
    }
}
