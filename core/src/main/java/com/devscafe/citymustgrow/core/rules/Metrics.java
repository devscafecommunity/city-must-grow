package com.devscafe.citymustgrow.core.rules;

import java.util.Map;

/** Named numbers rule conditions can read ({@code population}, {@code stock.minecraft:oak_log}...). */
public interface Metrics {

    double value(String name);

    boolean knows(String name);

    /** These metrics, and {@code other}'s for the names these do not know. */
    default Metrics orElse(Metrics other) {
        var first = this;
        return new Metrics() {
            @Override
            public double value(String name) {
                return first.knows(name) ? first.value(name) : other.value(name);
            }

            @Override
            public boolean knows(String name) {
                return first.knows(name) || other.knows(name);
            }
        };
    }

    /** Fixed metrics, mainly for tests. */
    static Metrics of(Map<String, Double> values) {
        var copy = Map.copyOf(values);
        return new Metrics() {
            @Override
            public double value(String name) {
                var value = copy.get(name);
                if (value == null) {
                    throw new IllegalArgumentException("unknown metric: " + name);
                }
                return value;
            }

            @Override
            public boolean knows(String name) {
                return copy.containsKey(name);
            }
        };
    }
}
