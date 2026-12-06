package com.devscafe.citymustgrow.core.village;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Objects;

/**
 * A building going up on a lot: which blueprint, how it is turned and how far along it is. A
 * {@link #repair()} goes over a building that already stands, putting back only what an attack
 * took (R3.12): the lot stays the village's and the building keeps counting as built meanwhile.
 */
public final class Construction {

    public record State(Lot lot, ResourceId blueprint, int rotation, int stepsDone, boolean repair) {

        public State(Lot lot, ResourceId blueprint, int rotation, int stepsDone) {
            this(lot, blueprint, rotation, stepsDone, false);
        }
    }

    private final Lot lot;
    private final ResourceId blueprint;
    private final int rotation;
    private final boolean repair;
    private int stepsDone;

    public Construction(Lot lot, ResourceId blueprint, int rotation) {
        this(lot, blueprint, rotation, false);
    }

    private Construction(Lot lot, ResourceId blueprint, int rotation, boolean repair) {
        this.lot = Objects.requireNonNull(lot, "lot");
        this.blueprint = Objects.requireNonNull(blueprint, "blueprint");
        this.rotation = Math.floorMod(rotation, 4);
        this.repair = repair;
    }

    /** Going over the building on {@code lot} again, to put back what is missing. */
    public static Construction repair(Lot lot, ResourceId blueprint, int rotation) {
        return new Construction(lot, blueprint, rotation, true);
    }

    public static Construction restore(State state) {
        var construction = new Construction(state.lot(), state.blueprint(), state.rotation(), state.repair());
        construction.stepsDone = state.stepsDone();
        return construction;
    }

    public boolean repair() {
        return repair;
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
        return new State(lot, blueprint, rotation, stepsDone, repair);
    }
}
