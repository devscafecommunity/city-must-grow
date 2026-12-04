package com.devscafe.citymustgrow.core.building;

import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.Comparator;
import java.util.stream.IntStream;

/**
 * Turning a blueprint on its lot. Rotations are clockwise quarter turns seen from above; oblong
 * blueprints only turn by halves so they keep the lot's width and depth.
 */
public final class Orientation {

    private Orientation() {
    }

    /** The rotation that best turns the blueprint's front towards {@code center} (lowest on ties). */
    public static int facingCenter(Blueprint blueprint, Lot lot, Position center) {
        double toCenterX = center.x() - (lot.origin().x() + (lot.width() - 1) / 2.0);
        double toCenterZ = center.z() - (lot.origin().z() + (lot.depth() - 1) / 2.0);
        int turnStep = blueprint.isSquare() ? 1 : 2;
        return IntStream.iterate(0, turns -> turns < 4, turns -> turns + turnStep).boxed()
                .max(Comparator.comparingDouble((Integer turns) -> {
                    var front = blueprint.front().rotated(turns);
                    return front.dx() * toCenterX + front.dz() * toCenterZ;
                }).thenComparing(Comparator.reverseOrder()))
                .orElse(0);
    }

    /** Where a placement ends up in the world for a lot and rotation. */
    public static Position place(Lot lot, Blueprint blueprint, int rotation, Placement placement) {
        int w = blueprint.width();
        int d = blueprint.depth();
        int x = placement.x();
        int z = placement.z();
        int[] turned = switch (Math.floorMod(rotation, 4)) {
            case 1 -> new int[] {d - 1 - z, x};
            case 2 -> new int[] {w - 1 - x, d - 1 - z};
            case 3 -> new int[] {z, w - 1 - x};
            default -> new int[] {x, z};
        };
        return new Position(lot.origin().x() + turned[0], lot.origin().y() + placement.y(), lot.origin().z() + turned[1]);
    }
}
