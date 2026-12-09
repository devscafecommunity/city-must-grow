package com.devscafe.citymustgrow.core.structure;

/** What a generator made of a recipe: a plan, or why there is none (and at which step it gave up). */
public sealed interface Outcome {

    record Built(StructurePlan plan) implements Outcome {
    }

    record Inviable(Phase phase, String reason) implements Outcome {
    }
}
