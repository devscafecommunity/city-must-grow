package com.devscafe.citymustgrow.core.village;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Objects;
import java.util.Optional;

/**
 * A building going up on a lot: which blueprint, how it is turned and how far along it is. A
 * {@link #repair()} goes over a building that already stands, putting back only what an attack
 * took (R3.12): the lot stays the village's and the building keeps counting as built meanwhile.
 * An improvement goes up where an older building stands ({@link #replaces()}): the builder may take
 * that building's blocks out of the way, and no others.
 */
public final class Construction {

    /** The building an improvement takes the place of: its lot, its blueprint and how it was turned. */
    public record Replaced(Lot lot, ResourceId blueprint, int rotation) {

        public Replaced {
            Objects.requireNonNull(lot, "lot");
            Objects.requireNonNull(blueprint, "blueprint");
            rotation = Math.floorMod(rotation, 4);
        }
    }

    public record State(Lot lot, ResourceId blueprint, int rotation, int stepsDone, boolean repair,
                        Optional<Replaced> replaces) {

        public State(Lot lot, ResourceId blueprint, int rotation, int stepsDone, boolean repair) {
            this(lot, blueprint, rotation, stepsDone, repair, Optional.empty());
        }

        public State(Lot lot, ResourceId blueprint, int rotation, int stepsDone) {
            this(lot, blueprint, rotation, stepsDone, false);
        }
    }

    private final Lot lot;
    private final ResourceId blueprint;
    private final int rotation;
    private final boolean repair;
    private final Optional<Replaced> replaces;
    private int stepsDone;

    public Construction(Lot lot, ResourceId blueprint, int rotation) {
        this(lot, blueprint, rotation, false);
    }

    private Construction(Lot lot, ResourceId blueprint, int rotation, boolean repair) {
        this(lot, blueprint, rotation, repair, Optional.empty());
    }

    private Construction(Lot lot, ResourceId blueprint, int rotation, boolean repair, Optional<Replaced> replaces) {
        this.lot = Objects.requireNonNull(lot, "lot");
        this.blueprint = Objects.requireNonNull(blueprint, "blueprint");
        this.rotation = Math.floorMod(rotation, 4);
        this.repair = repair;
        this.replaces = Objects.requireNonNull(replaces, "replaces");
    }

    /** {@code blueprint} going up on {@code lot} in the place of the building {@code replaced}. */
    public static Construction upgrade(Lot lot, ResourceId blueprint, int rotation, Replaced replaced) {
        return new Construction(lot, blueprint, rotation, false, Optional.of(replaced));
    }

    /** Going over the building on {@code lot} again, to put back what is missing. */
    public static Construction repair(Lot lot, ResourceId blueprint, int rotation) {
        return new Construction(lot, blueprint, rotation, true);
    }

    public static Construction restore(State state) {
        var construction = new Construction(state.lot(), state.blueprint(), state.rotation(), state.repair(),
                state.replaces());
        construction.stepsDone = state.stepsDone();
        return construction;
    }

    public boolean repair() {
        return repair;
    }

    /** The building this work takes the place of, if it is an improvement. */
    public Optional<Replaced> replaces() {
        return replaces;
    }

    public Lot lot() {
        return lot;
    }

    public ResourceId blueprint() {
        return blueprint;
    }

    public int rotation() {
        return rotation;
    }

    public int stepsDone() {
        return stepsDone;
    }

    public void advance() {
        stepsDone++;
    }

    public State state() {
        return new State(lot, blueprint, rotation, stepsDone, repair, replaces);
    }
}
