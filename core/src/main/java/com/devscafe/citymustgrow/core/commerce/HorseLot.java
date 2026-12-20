package com.devscafe.citymustgrow.core.commerce;

import java.util.Objects;

/**
 * One horse the dealer has for sale today: its grade, its numbers, its coat and markings (vanilla's
 * {@code Variant} and {@code Markings}, by index) and its price in emeralds.
 */
public record HorseLot(int index, HorseGrade grade, HorseStats stats, int coat, int markings, long price) {

    public HorseLot {
        Objects.requireNonNull(grade, "grade");
        Objects.requireNonNull(stats, "stats");
        if (price < 1) {
            throw new IllegalArgumentException("a horse costs at least an emerald");
        }
    }
}
