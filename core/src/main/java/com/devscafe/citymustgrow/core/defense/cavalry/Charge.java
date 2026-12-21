package com.devscafe.citymustgrow.core.defense.cavalry;

import java.util.List;

/**
 * A blow struck from a horse on the move hits harder (decision arvores-de-tropas §11): the faster the
 * horse goes, the more the weight of horse and rider is behind the weapon. A walk adds nothing.
 */
public final class Charge {

    /** From this pace (blocks a tick), what it adds: the fastest first. */
    private record Pace(double from, double bonus) {
    }

    private static final List<Pace> PACES = List.of(
            new Pace(0.45, 4),   // a gallop: a charge
            new Pace(0.25, 2));  // a trot

    private Charge() {
    }

    /** The extra damage of a blow struck from a horse going {@code blocksPerTick}. */
    public static double bonus(double blocksPerTick) {
        return PACES.stream().filter(pace -> blocksPerTick >= pace.from()).findFirst().map(Pace::bonus).orElse(0.0);
    }
}
