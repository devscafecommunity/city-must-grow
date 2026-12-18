package com.devscafe.citymustgrow.core.village;

import java.util.ArrayList;
import java.util.List;

/**
 * What outlines a village on the ground, as far as its plan knows it: its center and the whole edge
 * of every lot, so its land and its wall keep their margin from every side of every building
 * (RP.8). The world adds what only it knows (points of interest, a generated village's pieces).
 */
public final class Outline {

    /** A building's edge is marked every this many blocks. */
    public static final int EDGE_STEP = 3;

    private Outline() {
    }

    /** The center and the edges of every lot of the village. */
    public static List<Position> of(Village village) {
        var outline = new ArrayList<Position>();
        outline.add(village.site().center());
        village.plan().lots().forEach(lot -> outline.addAll(edge(lot.origin().x(), lot.origin().z(), lot.maxX(),
                lot.maxZ(), lot.origin().y())));
        return List.copyOf(outline);
    }

    /** Points along the edge of a rectangle, every {@link #EDGE_STEP} blocks, corners included. */
    public static List<Position> edge(int minX, int minZ, int maxX, int maxZ, int y) {
        var points = new ArrayList<Position>();
        for (int x = minX; x <= maxX; x += EDGE_STEP) {
            points.add(new Position(x, y, minZ));
            points.add(new Position(x, y, maxZ));
        }
        for (int z = minZ; z <= maxZ; z += EDGE_STEP) {
            points.add(new Position(minX, y, z));
            points.add(new Position(maxX, y, z));
        }
        points.add(new Position(maxX, y, minZ));
        points.add(new Position(minX, y, maxZ));
        points.add(new Position(maxX, y, maxZ));
        return points;
    }
}
