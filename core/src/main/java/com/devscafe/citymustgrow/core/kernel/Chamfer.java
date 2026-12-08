package com.devscafe.citymustgrow.core.kernel;

/**
 * Distances over a grid of columns, by the 3-4 chamfer: a step straight counts
 * {@link #STRAIGHT}, a step diagonally {@link #DIAGONAL}, so a shape grown by a distance comes out
 * round, not square. Two passes over the grid, whatever the number of sources.
 */
public final class Chamfer {

    /** A block straight ahead: distances are in thirds of a block. */
    public static final int STRAIGHT = 3;
    public static final int DIAGONAL = 4;

    private Chamfer() {
    }

    /**
     * The distance (in thirds of a block) from each cell to the nearest source cell; the grid is
     * {@code width} wide, cell {@code (x, z)} at index {@code x + z * width}. Very large where there
     * is no source at all.
     */
    public static int[] distances(boolean[] sources, int width, int depth) {
        int far = Integer.MAX_VALUE / 2;
        var distance = new int[sources.length];
        for (int i = 0; i < sources.length; i++) {
            distance[i] = sources[i] ? 0 : far;
        }
        for (int z = 0; z < depth; z++) {
            for (int x = 0; x < width; x++) {
                int i = x + z * width;
                if (x > 0) {
                    distance[i] = Math.min(distance[i], distance[i - 1] + STRAIGHT);
                }
                if (z > 0) {
                    distance[i] = Math.min(distance[i], distance[i - width] + STRAIGHT);
                    if (x > 0) {
                        distance[i] = Math.min(distance[i], distance[i - width - 1] + DIAGONAL);
                    }
                    if (x + 1 < width) {
                        distance[i] = Math.min(distance[i], distance[i - width + 1] + DIAGONAL);
                    }
                }
            }
        }
        for (int z = depth - 1; z >= 0; z--) {
            for (int x = width - 1; x >= 0; x--) {
                int i = x + z * width;
                if (x + 1 < width) {
                    distance[i] = Math.min(distance[i], distance[i + 1] + STRAIGHT);
                }
                if (z + 1 < depth) {
                    distance[i] = Math.min(distance[i], distance[i + width] + STRAIGHT);
                    if (x + 1 < width) {
                        distance[i] = Math.min(distance[i], distance[i + width + 1] + DIAGONAL);
                    }
                    if (x > 0) {
                        distance[i] = Math.min(distance[i], distance[i + width - 1] + DIAGONAL);
                    }
                }
            }
        }
        return distance;
    }
}
