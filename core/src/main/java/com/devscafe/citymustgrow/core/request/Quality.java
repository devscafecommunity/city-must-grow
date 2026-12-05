package com.devscafe.citymustgrow.core.request;

import com.devscafe.citymustgrow.core.kernel.SimRandom;

/**
 * How good an enchanted item comes out. Vanilla enchants a villager's goods with
 * {@code enchant_with_levels} of 5 to 19 levels. A request stays inside that range and inside
 * the window of the villager's level (a young villager never reaches the top). Four grades split
 * the window into overlapping slices, from the lower half to the upper half; paying for a higher
 * grade moves the roll up inside the window, never out of it.
 *
 * <p>The roll is the mean of two uniform draws over the grade's slice: bounded by construction
 * (truncated, never clamped, so there is no pile-up at the edges) and centred in the slice.
 */
public final class Quality {

    /** The lowest enchantment levels vanilla gives a traded item. */
    public static final int VANILLA_MIN = 5;
    /** The highest enchantment levels vanilla gives a traded item. */
    public static final int VANILLA_MAX = 19;
    /** Grades 0 to {@code GRADES - 1}. */
    public static final int GRADES = 4;

    private Quality() {
    }

    /** An inclusive range of enchantment levels, always inside the vanilla range. */
    public record Range(int min, int max) {

        public Range {
            if (min < VANILLA_MIN || max > VANILLA_MAX || min > max) {
                throw new IllegalArgumentException(
                        "outside the vanilla range " + VANILLA_MIN + ".." + VANILLA_MAX + ": " + min + ".." + max);
            }
        }

        public boolean contains(int value) {
            return value >= min && value <= max;
        }
    }

    /** The slice of {@code window} that {@code grade} rolls in. */
    public static Range slice(Range window, int grade) {
        if (grade < 0 || grade >= GRADES) {
            throw new IllegalArgumentException("grade must be within 0.." + (GRADES - 1) + ": " + grade);
        }
        int span = window.max() - window.min();
        int low = window.min() + Math.round(span * grade / 6f);
        int high = window.min() + Math.round(span * (grade + 3) / 6f);
        return new Range(low, high);
    }

    /** The enchantment levels of one item, from the slice of the grade. */
    public static int roll(SimRandom random, Range window, int grade) {
        var slice = slice(window, grade);
        int width = slice.max() - slice.min();
        return slice.min() + (random.nextInt(width + 1) + random.nextInt(width + 1)) / 2;
    }
}
