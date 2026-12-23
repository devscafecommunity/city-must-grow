package com.devscafe.citymustgrow.core.structure;

import java.util.List;

/** The refinements each kind of structure is held to. */
public final class Refinements {

    /**
     * What a house is held to. Each bound is where the generator stands today, or just inside it
     * ({@code SurveyTest} draws every size and fails if one is broken): tighten one once the
     * generator is past it.
     */
    public static final List<Refinement> HOUSE = List.of(
            new Refinement("windows", Measures.WINDOW_SHARE, 0.06, 0.25, "a house is neither a shed nor a greenhouse"),
            // What furnishes a room stands on its floor: the pass that puts it leaves this much, and a house is held to it.
            new Refinement("room_to_walk", Measures.FREE_FLOOR, Furnishing.ROOM_TO_WALK, 1, "most of the floor is left to walk on"),
            new Refinement("furnished", Measures.FURNISHINGS, 3, Double.MAX_VALUE,
                    "no house is a bare box inside: a hearth or an oven, somewhere to sit or to keep things"),
            new Refinement("room_per_sleeper", Measures.FLOOR_PER_BED, 5, Double.MAX_VALUE, "no bed without floor of its own"),
            new Refinement("door_by_the_middle", Measures.DOOR_OFFSET, 0, 0.5, "the door is nearer the middle of its wall than a corner"),
            new Refinement("a_light", Measures.LIGHTS, 1, Double.MAX_VALUE, "no house is dark inside"),
            new Refinement("roof_in_measure", Measures.ROOF_SHARE, 0.1, 0.4, "the roof does not outweigh the house"),
            new Refinement("more_than_a_box", Measures.SHELL_ROLES, 8, Double.MAX_VALUE,
                    "a house is built of more than walls and a roof: a base, a frame, something over the ridge"));

    private Refinements() {
    }

    /** The refinements of a kind of structure; none for a kind that has none yet. */
    public static List<Refinement> of(String type) {
        return type.equals(HouseGenerator.TYPE) ? HOUSE : List.of();
    }
}
