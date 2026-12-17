package com.devscafe.citymustgrow.core.structure;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Something a good structure has beyond being sound: one of its {@link Measures} kept between two
 * bounds. Rules are tightened as the generator gets better: a survey shows how the measure spreads,
 * the generator is mended, and the bound moves to hold what was won.
 */
public record Refinement(String name, String measure, double min, double max, String says) {

    public Refinement {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(measure, "measure");
        Objects.requireNonNull(says, "says");
        if (min > max) {
            throw new IllegalArgumentException(name + ": " + min + " is over " + max);
        }
    }

    /** What is wrong with a structure of these measures, if anything is. */
    public Optional<String> broken(Map<String, Double> measures) {
        var value = measures.get(measure);
        if (value == null) {
            return Optional.of(name + ": no measure " + measure);
        }
        return value < min || value > max
                ? Optional.of("%s: %s is %s, not %s to %s".formatted(name, measure, Survey.number(value), Survey.number(min),
                        Survey.number(max)))
                : Optional.empty();
    }
}
