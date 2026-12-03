package com.devscafe.citymustgrow.core.economy;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Objects;

/** One output of a job: {@code perWorkerPerDay} units of {@code resource} per assigned villager. */
public record Yield(ResourceId resource, double perWorkerPerDay) {

    public Yield {
        Objects.requireNonNull(resource, "resource");
        if (perWorkerPerDay < 0) {
            throw new IllegalArgumentException("yield must be >= 0: " + perWorkerPerDay);
        }
    }
}
