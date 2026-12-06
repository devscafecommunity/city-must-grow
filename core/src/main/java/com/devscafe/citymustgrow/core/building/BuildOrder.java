package com.devscafe.citymustgrow.core.building;

import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * The order a blueprint is built in, as a builder would (R2.7): first the ground, the two layers
 * under the lot filled where the ground is lower than the levelled lot (stone under its edge, the
 * {@link Placement.Kind#FOUNDATION}, soil inside); then the body layer by layer upwards, each layer
 * cleared (air) before it is filled, so the walls rise and the roof closes it last; then the
 * details (doors, beds, torches, furniture), bottom up. Rows go north to south, west to east.
 */
public final class BuildOrder {

    public static final int FILL_DEPTH = 2;

    private static final Comparator<Placement> STAGES = Comparator
            .comparingInt((Placement placement) -> placement.kind() == Placement.Kind.DETAIL ? 1 : 0)
            .thenComparingInt(Placement::y)
            .thenComparing(placement -> placement.kind() == Placement.Kind.AIR ? 0 : 1)
            .thenComparingInt(Placement::z)
            .thenComparingInt(Placement::x);

    private BuildOrder() {
    }

    public static List<Placement> steps(Blueprint blueprint) {
        var ground = IntStream.rangeClosed(1, FILL_DEPTH).map(depth -> FILL_DEPTH + 1 - depth).boxed()
                .flatMap(depth -> IntStream.range(0, blueprint.depth()).boxed()
                        .flatMap(z -> IntStream.range(0, blueprint.width())
                                .mapToObj(x -> new Placement(x, -depth, z, Placement.NO_STATE,
                                        isEdge(blueprint, x, z) ? Placement.Kind.FOUNDATION : Placement.Kind.FILL))));
        return Stream.concat(ground, blueprint.placements().stream().sorted(STAGES)).toList();
    }

    /** Whether the column is on the lot's edge, where the foundation goes. */
    public static boolean isEdge(Blueprint blueprint, int x, int z) {
        return x == 0 || z == 0 || x == blueprint.width() - 1 || z == blueprint.depth() - 1;
    }
}
