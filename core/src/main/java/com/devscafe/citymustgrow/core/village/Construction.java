package com.devscafe.citymustgrow.core.village;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Objects;

/** A building going up on a lot: which blueprint, how it is turned and how far along it is. */
public final class Construction {

    public record State(Lot lot, ResourceId blueprint, int rotation, int stepsDone) {
    }

    private final Lot lot;
    private final ResourceId blueprint;
    private final int rotation;
    private int stepsDone;

    public Construction(Lot lot, ResourceId blueprint, int rotation) {
        this.lot = Objects.requireNonNull(lot, "lot");
        this.blueprint = Objects.requireNonNull(blueprint, "blueprint");
        this.rotation = Math.floorMod(rotation, 4);
    }

    public static Construction restore(State state) {
        var construction = new Construction(state.lot(), state.blueprint(), state.rotation());
        construction.stepsDone = state.stepsDone();
        return construction;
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
        return new State(lot, blueprint, rotation, stepsDone);
    }
}
