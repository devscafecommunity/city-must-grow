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
        // An oblong blueprint lies along its lot: a quarter turn only where the lot is the other way round.
        boolean sideways = !blueprint.isSquare() && lot.width() == blueprint.depth() && lot.depth() == blueprint.width();
        int first = sideways ? 1 : 0;
        int turnStep = blueprint.isSquare() ? 1 : 2;
        return IntStream.iterate(first, turns -> turns < 4, turns -> turns + turnStep).boxed()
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

    /**
     * The other way round: where in the blueprint (x, y, z of a placement) the world position
     * {@code at} falls for a lot and rotation; outside the blueprint's box if the building does not
     * reach there.
     */
    public static Position local(Lot lot, Blueprint blueprint, int rotation, Position at) {
        int w = blueprint.width();
        int d = blueprint.depth();
        int tx = at.x() - lot.origin().x();
        int tz = at.z() - lot.origin().z();
        int[] local = switch (Math.floorMod(rotation, 4)) {
            case 1 -> new int[] {tz, d - 1 - tx};
            case 2 -> new int[] {w - 1 - tx, d - 1 - tz};
            case 3 -> new int[] {w - 1 - tz, tx};
            default -> new int[] {tx, tz};
        };
        return new Position(local[0], at.y() - lot.origin().y(), local[1]);
    }
}
