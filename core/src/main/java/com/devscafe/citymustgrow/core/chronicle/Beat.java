package com.devscafe.citymustgrow.core.chronicle;

/**
 * A place in a page with some ways of wording it: {@code citymustgrow.day.<id>.<n>} for each
 * {@code n} below {@code variants}, in every language the mod ships.
 */
public record Beat(String id, int variants) {

    public static final String PREFIX = "citymustgrow.day.";

    public Beat {
        if (variants < 1) {
            throw new IllegalArgumentException("a beat needs a wording: " + id);
        }
    }

    public String key(int variant) {
        return PREFIX + id + "." + variant;
    }
}
