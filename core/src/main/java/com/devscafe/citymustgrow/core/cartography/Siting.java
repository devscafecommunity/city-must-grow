package com.devscafe.citymustgrow.core.cartography;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Land;
import java.util.ArrayList;
import java.util.List;

/**
 * Where a building may go once the governor has given orders: the village's land less every lot
 * that would touch land kept clear, a zone kept for another kind or a road drawn; tried first near
 * the pin's spot (for the pinned building), then inside the zones kept for its kind, then on the
 * rest of the land it may use. The lot planner places a lot where its middle column is on the land
 * it is given, so each land holds only the middles whose whole lot is allowed.
 */
public final class Siting {

    private Siting() {
    }

    /**
     * The lands the planner tries in turn for a lot {@code width} by {@code depth} of a
     * {@code building} for {@code use}, on the village's {@code land}. Just the land when nothing
     * ordered touches the building.
     */
    public static List<Land> lands(Orders orders, Land land, Use use, ResourceId building, int width, int depth) {
        var pinned = orders.pin().filter(pin -> pin.building().equals(building)).flatMap(Pin::spot);
        if (orders.zones().isEmpty() && orders.roads().isEmpty() && pinned.isEmpty()) {
            return List.of(land);
        }
        var blocked = Blocked.of(orders, use, land, Math.max(width, depth));
        var allowed = land.where((x, z) -> blocked.free(x - width / 2, z - depth / 2, x - width / 2 + width - 1,
                z - depth / 2 + depth - 1));
        var lands = new ArrayList<Land>();
        pinned.ifPresent(spot -> lands.add(allowed.where((x, z) ->
                (long) (x - spot.x()) * (x - spot.x()) + (long) (z - spot.z()) * (z - spot.z())
                        <= (long) OrderDesk.PIN_REACH * OrderDesk.PIN_REACH)));
        var own = orders.zones().stream().filter(zone -> zone.kind().name().equals(use.name())).toList();
        if (!own.isEmpty()) {
            lands.add(allowed.where((x, z) -> own.stream().anyMatch(zone -> zone.contains(x, z))));
        }
        lands.add(allowed);
        return List.copyOf(lands);
    }

    /** Whether a lot over the box may stand there by the orders (no land kept clear or for another kind, no road). */
    public static boolean allows(Orders orders, Use use, int x0, int z0, int x1, int z1) {
        return orders.zones().stream().noneMatch(zone -> !zone.kind().admits(use) && zone.overlaps(x0, z0, x1, z1))
                && orders.roads().stream().noneMatch(road -> road.columns().stream()
                        .anyMatch(column -> column.x() >= x0 && column.x() <= x1 && column.z() >= z0 && column.z() <= z1));
    }

    /**
     * The columns round a land a building for one use may not take, with sums over them so a box is
     * asked about at once (each land column is asked once a lot).
     */
    private static final class Blocked {

        private final int left;
        private final int top;
        private final int side;
        private final int[] sums;

        private Blocked(int left, int top, int side, int[] sums) {
            this.left = left;
            this.top = top;
            this.side = side;
            this.sums = sums;
        }

        static Blocked of(Orders orders, Use use, Land land, int lot) {
            int reach = land.radius() + lot + 1;
            int left = land.center().x() - reach;
            int top = land.center().z() - reach;
            int side = 2 * reach + 1;
            var cells = new boolean[side * side];
            for (var zone : orders.zones()) {
                if (zone.kind().admits(use)) {
                    continue;
                }
                for (int x = Math.max(zone.minX(), left); x <= Math.min(zone.maxX(), left + side - 1); x++) {
                    for (int z = Math.max(zone.minZ(), top); z <= Math.min(zone.maxZ(), top + side - 1); z++) {
                        cells[(x - left) + (z - top) * side] = true;
                    }
                }
            }
            for (var road : orders.roads()) {
                for (var column : road.columns()) {
                    int x = column.x() - left;
                    int z = column.z() - top;
                    if (x >= 0 && x < side && z >= 0 && z < side) {
                        cells[x + z * side] = true;
                    }
                }
            }
            // Sums over the box from the corner to each cell, one row and column of zeros before.
            var sums = new int[(side + 1) * (side + 1)];
            for (int z = 0; z < side; z++) {
                for (int x = 0; x < side; x++) {
                    sums[(x + 1) + (z + 1) * (side + 1)] = (cells[x + z * side] ? 1 : 0) + sums[x + (z + 1) * (side + 1)]
                            + sums[(x + 1) + z * (side + 1)] - sums[x + z * (side + 1)];
                }
            }
            return new Blocked(left, top, side, sums);
        }

        /** Whether no column of the box is blocked (columns past the grid are not). */
        boolean free(int x0, int z0, int x1, int z1) {
            int a = Math.clamp(x0 - left, 0, side);
            int b = Math.clamp(z0 - top, 0, side);
            int c = Math.clamp(x1 - left + 1, 0, side);
            int d = Math.clamp(z1 - top + 1, 0, side);
            if (a >= c || b >= d) {
                return true;
            }
            int row = side + 1;
            return sums[c + d * row] - sums[a + d * row] - sums[c + b * row] + sums[a + b * row] == 0;
        }
    }
}
