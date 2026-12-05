package com.devscafe.citymustgrow.core.economy;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.kernel.Ordered;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** The economic rules of the world: available jobs and the diet. Pure data. */
public record Economy(List<JobDefinition> jobs, Diet diet) {

    public Economy {
        jobs = List.copyOf(jobs);
        Objects.requireNonNull(diet, "diet");
    }

    public Map<ResourceId, Double> weights() {
        return jobs.stream().collect(Ordered.toMap(JobDefinition::job, JobDefinition::weight));
    }
}
