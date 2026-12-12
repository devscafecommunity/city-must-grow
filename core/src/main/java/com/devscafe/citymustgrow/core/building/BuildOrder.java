package com.devscafe.citymustgrow.core.building;

import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;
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

    private static final Comparator<Position> TOP_DOWN = Comparator.comparingInt(Position::y).reversed()
            .thenComparing(Comparator.naturalOrder());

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

    /** A building as it stands: what it was built from, on which lot, turned how. */
    public record Standing(Blueprint blueprint, Lot lot, int rotation) {
    }

    /**
     * The steps of an improvement: {@code blueprint} built on {@code lot} as any building, then
     * what is left of the building it replaces ({@code old}, on {@code oldLot}) wherever the new one
     * puts nothing (a wall left standing in what is now the garden), taken away from the top down.
     * The old building's blocks in the new one's way go as each layer is reached, so its beds stay
     * until the work gets to them.
     */
    public static List<Placement> upgrade(Blueprint blueprint, Lot lot, int rotation, Blueprint old, Lot oldLot, int oldRotation) {
        return upgrade(blueprint, lot, rotation, List.of(new Standing(old, oldLot, oldRotation)));
    }

    /**
     * As above, for every building the work takes down ({@code olds}: the one improved and any
     * neighbour joined to it). Where one of them had its floor and the new building puts nothing,
     * the ground is made good with soil, so no pit is left in the garden.
     */
    public static List<Placement> upgrade(Blueprint blueprint, Lot lot, int rotation, List<Standing> olds) {
        var covered = new TreeSet<Position>();
        // Soil the new building only asks for where there is none (its garden, its yard) puts nothing there:
        // the old floor under it goes like the rest.
        blueprint.placements().stream().filter(placement -> !placement.kind().levels())
                .forEach(placement -> covered.add(new Position(placement.x(), placement.y(), placement.z())));
        var gone = new TreeSet<Position>(TOP_DOWN);
        var floors = new TreeSet<Position>();
        for (var old : olds) {
            old.blueprint().placements().stream()
                    .filter(placement -> placement.kind().builds())
                    .forEach(placement -> {
                        var at = Orientation.local(lot, blueprint, rotation,
                                Orientation.place(old.lot(), old.blueprint(), old.rotation(), placement));
                        if (!covered.contains(at)) {
                            gone.add(at);
                            if (placement.y() == 0) {
                                floors.add(at);
                            }
                        }
                    });
        }
        return Stream.of(steps(blueprint).stream(),
                        gone.stream().map(at -> new Placement(at.x(), at.y(), at.z(), Placement.NO_STATE, Placement.Kind.AIR)),
                        floors.stream().map(at -> new Placement(at.x(), at.y(), at.z(), Placement.NO_STATE, Placement.Kind.FILL)))
                .flatMap(steps -> steps)
                .toList();
    }

    /**
     * The steps of a demolition: everything {@code blueprint} built taken away from the top down,
     * then soil where its floor was, so the ground is whole again.
     */
    public static List<Placement> demolition(Blueprint blueprint) {
        var gone = new TreeSet<Position>(TOP_DOWN);
        var floors = new TreeSet<Position>();
        blueprint.placements().stream()
                .filter(placement -> placement.kind().builds())
                .forEach(placement -> {
                    var at = new Position(placement.x(), placement.y(), placement.z());
                    gone.add(at);
                    if (placement.y() == 0) {
                        floors.add(at);
                    }
                });
        return Stream.concat(
                        gone.stream().map(at -> new Placement(at.x(), at.y(), at.z(), Placement.NO_STATE, Placement.Kind.AIR)),
                        floors.stream().map(at -> new Placement(at.x(), at.y(), at.z(), Placement.NO_STATE, Placement.Kind.FILL)))
                .toList();
    }

    /** Whether the column is on the lot's edge, where the foundation goes. */
    public static boolean isEdge(Blueprint blueprint, int x, int z) {
        return x == 0 || z == 0 || x == blueprint.width() - 1 || z == blueprint.depth() - 1;
    }
}
