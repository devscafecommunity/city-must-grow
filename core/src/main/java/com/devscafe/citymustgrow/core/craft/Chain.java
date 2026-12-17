package com.devscafe.citymustgrow.core.craft;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Collections;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

/**
 * One step of a production chain (R1.32): the villagers of {@code job}, at least at
 * {@code minLevel}, turn {@code inputs} into {@code outputs}. The raw inputs sit in stock for
 * {@code maturityDays} first, so players get a window to buy them before the artisans do.
 *
 * @param id               the chain's name
 * @param job              the job whose workers craft (a job of the economy)
 * @param minLevel         level (1..5) the best worker of the job needs
 * @param inputs           what one batch consumes
 * @param outputs          what one batch makes
 * @param maturityDays     days the inputs must have been in stock, enough for a batch, before it is crafted
 * @param batchesPerWorker batches one worker makes in a day
 * @param workshop         the family of workshop ({@code citymustgrow:forge}) its craftsmen work at, if any: then
 *                         only the craftsmen who worked at one of the village's workshops of that family
 *                         today count ({@link CraftingContext#craftsmen}), each at a workstation of its
 *                         own, so a workshop of a higher grade (a workstation more) makes more
 */
public record Chain(ResourceId id, ResourceId job, int minLevel, NavigableMap<ResourceId, Long> inputs,
                    NavigableMap<ResourceId, Long> outputs, int maturityDays, int batchesPerWorker,
                    Optional<ResourceId> workshop) {

    /** A chain its job's workers anywhere make. */
    public Chain(ResourceId id, ResourceId job, int minLevel, NavigableMap<ResourceId, Long> inputs,
                 NavigableMap<ResourceId, Long> outputs, int maturityDays, int batchesPerWorker) {
        this(id, job, minLevel, inputs, outputs, maturityDays, batchesPerWorker, Optional.empty());
    }

    public Chain {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(job, "job");
        Objects.requireNonNull(workshop, "workshop");
        if (minLevel < 1 || minLevel > 5 || maturityDays < 0 || batchesPerWorker < 1) {
            throw new IllegalArgumentException("bad chain " + id);
        }
        if (inputs.isEmpty() || outputs.isEmpty() || inputs.values().stream().anyMatch(n -> n <= 0)
                || outputs.values().stream().anyMatch(n -> n <= 0)) {
            throw new IllegalArgumentException("a chain turns something into something, in whole positive amounts: " + id);
        }
        inputs = Collections.unmodifiableNavigableMap(new TreeMap<>(inputs));
        outputs = Collections.unmodifiableNavigableMap(new TreeMap<>(outputs));
    }
}
