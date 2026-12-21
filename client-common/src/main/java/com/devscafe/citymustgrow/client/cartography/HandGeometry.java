package com.devscafe.citymustgrow.client.cartography;

import com.devscafe.citymustgrow.protocol.HandView;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** Where things are on the plan: what lies under a column, where to look first. Pure, tested without the game. */
public final class HandGeometry {

    private HandGeometry() {
    }

    /** The lot over the column, the smallest if several (a house on its hall's grounds), never a proposal. */
    public static Optional<HandView.LotLine> lotAt(HandView view, int x, int z) {
        return view.lots().stream()
                .filter(lot -> lot.kind() != HandView.LotKind.PROPOSED && lot.contains(x, z))
                .min(Comparator.comparingInt(lot -> lot.width() * lot.depth()));
    }

    /** The zone over the column, if any. */
    public static Optional<HandView.ZoneLine> zoneAt(HandView view, int x, int z) {
        return view.zones().stream().filter(zone -> zone.contains(x, z)).findFirst();
    }

    /** Where the village would put the pinned building, if the server proposed a lot. */
    public static Optional<HandView.LotLine> proposal(HandView view) {
        return view.lots().stream().filter(lot -> lot.kind() == HandView.LotKind.PROPOSED).findFirst();
    }

    /** The middle column of a lot: a pin there keeps the proposal. */
    public static int[] middle(HandView.LotLine lot) {
        return new int[] {lot.x() + lot.width() / 2, lot.z() + lot.depth() / 2};
    }

    /** The points the map frames when it opens: the land's edge, else the village's lots, else its center. */
    public static List<double[]> framed(HandView view) {
        var points = new ArrayList<double[]>();
        view.edge().forEach(column -> points.add(new double[] {column.x(), column.z()}));
        if (points.isEmpty()) {
            view.lots().forEach(lot -> {
                points.add(new double[] {lot.x(), lot.z()});
                points.add(new double[] {lot.x() + lot.width(), lot.z() + lot.depth()});
            });
        }
        if (points.isEmpty()) {
            points.add(new double[] {view.x(), view.z()});
        }
        return points;
    }

    /** The view's scale that fits {@code points} in a box of {@code width} by {@code height} pixels, within the map's steps. */
    public static double fit(List<double[]> points, int width, int height) {
        double minX = points.stream().mapToDouble(p -> p[0]).min().orElse(0);
        double maxX = points.stream().mapToDouble(p -> p[0]).max().orElse(0);
        double minZ = points.stream().mapToDouble(p -> p[1]).min().orElse(0);
        double maxZ = points.stream().mapToDouble(p -> p[1]).max().orElse(0);
        double span = Math.max(16, Math.max(maxX - minX, maxZ - minZ) + 8);
        return Math.clamp(Math.min(width, height) / span, MOST_FAR, MOST_NEAR);
    }

    /** The middle of {@code points}: x, then z. */
    public static double[] centre(List<double[]> points) {
        double minX = points.stream().mapToDouble(p -> p[0]).min().orElse(0);
        double maxX = points.stream().mapToDouble(p -> p[0]).max().orElse(0);
        double minZ = points.stream().mapToDouble(p -> p[1]).min().orElse(0);
        double maxZ = points.stream().mapToDouble(p -> p[1]).max().orElse(0);
        return new double[] {(minX + maxX) / 2, (minZ + maxZ) / 2};
    }

    /** The farthest the map goes, pixels a block. */
    public static final double MOST_FAR = 0.5;
    /** The closest the map comes, pixels a block. */
    public static final double MOST_NEAR = 8;

    /** One step of the wheel closer ({@code steps} above 0) or farther. */
    public static double zoomed(double scale, int steps) {
        return Math.clamp(scale * Math.pow(Math.sqrt(2), steps), MOST_FAR, MOST_NEAR);
    }
}
