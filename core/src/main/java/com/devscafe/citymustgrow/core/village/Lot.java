package com.devscafe.citymustgrow.core.village;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Objects;

/**
 * A piece of land reserved for one building. {@code origin} is the lot's minimum x/z corner at
 * ground level: the y of the (levelled) ground the building stands on.
 */
public record Lot(ResourceId building, Position origin, int width, int depth) {

    public Lot {
        Objects.requireNonNull(building, "building");
        Objects.requireNonNull(origin, "origin");
        if (width <= 0 || depth <= 0) {
            throw new IllegalArgumentException("lot size must be positive: " + width + "x" + depth);
        }
    }

    public int maxX() {
        return origin.x() + width - 1;
    }

    public int maxZ() {
        return origin.z() + depth - 1;
    }

    /** Whether the two lots, each grown by {@code margin} blocks on every side, touch. */
    public boolean overlaps(Lot other, int margin) {
        return origin.x() - margin <= other.maxX() && other.origin.x() <= maxX() + margin
                && origin.z() - margin <= other.maxZ() && other.origin.z() <= maxZ() + margin;
    }

    /** Squared horizontal distance from {@code point} to the closest column of the lot. */
    public long distanceSquaredTo(Position point) {
        long dx = Math.max(0, Math.max(origin.x() - point.x(), point.x() - maxX()));
        long dz = Math.max(0, Math.max(origin.z() - point.z(), point.z() - maxZ()));
        return dx * dx + dz * dz;
    }
}
