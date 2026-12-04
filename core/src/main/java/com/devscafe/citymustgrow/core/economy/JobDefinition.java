package com.devscafe.citymustgrow.core.economy;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.List;
import java.util.Objects;

/**
 * A job villagers can hold (a vanilla profession such as {@code minecraft:farmer} or a mod role
 * such as {@code citymustgrow:woodcutter}), how much of the workforce it wants by default
 * ({@code weight}) and what one worker produces per day: its {@code yields} (topped up when
 * villagers work physically) and rare {@code finds} (an emerald in the rock), which physical work
 * never delivers and are always found at their daily rate: the village's own income.
 */
public record JobDefinition(ResourceId job, double weight, List<Yield> yields, List<Yield> finds) {

    public JobDefinition {
        Objects.requireNonNull(job, "job");
        if (weight < 0) {
            throw new IllegalArgumentException("weight must be >= 0: " + weight);
        }
        yields = List.copyOf(yields);
        finds = List.copyOf(finds);
    }

    /** No rare finds. */
    public JobDefinition(ResourceId job, double weight, List<Yield> yields) {
        this(job, weight, yields, List.of());
    }
}
