package com.devscafe.citymustgrow.core.rules;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Objects;

/** Multiplies a job's workforce weight by {@code factor} for {@code days} days, starting today. */
public record AdjustJobWeight(ResourceId job, double factor, int days) implements RuleAction {

    public AdjustJobWeight {
        Objects.requireNonNull(job, "job");
        if (factor < 0 || days <= 0) {
            throw new IllegalArgumentException("factor must be >= 0 and days > 0");
        }
    }

    @Override
    public void apply(Village village, long day) {
        village.policies().setJobModifier(job, factor, day + days);
    }
}
