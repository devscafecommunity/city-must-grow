package com.devscafe.citymustgrow.core.building;

import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * The order a blueprint is built in: first the two soil layers under the lot are filled where the
 * ground is lower than the levelled lot, then layer by layer upwards, each layer cleared (air)
 * before it is filled (solid), rows north to south, west to east.
 */
public final class BuildOrder {

    public static final int FILL_DEPTH = 2;

    private static final Comparator<Placement> LAYERS = Comparator.comparingInt(Placement::y)
            .thenComparing(placement -> placement.kind() == Placement.Kind.AIR ? 0 : 1)
            .thenComparingInt(Placement::z)
            .thenComparingInt(Placement::x);

    private BuildOrder() {
    }

    public static List<Placement> steps(Blueprint blueprint) {
        var fill = IntStream.rangeClosed(1, FILL_DEPTH).map(depth -> FILL_DEPTH + 1 - depth).boxed()
                .flatMap(depth -> IntStream.range(0, blueprint.depth()).boxed()
                        .flatMap(z -> IntStream.range(0, blueprint.width())
                                .mapToObj(x -> new Placement(x, -depth, z, Placement.NO_STATE, Placement.Kind.FILL))));
        return Stream.concat(fill, blueprint.placements().stream().sorted(LAYERS)).toList();
    }
}
