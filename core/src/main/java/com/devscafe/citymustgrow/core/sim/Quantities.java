package com.devscafe.citymustgrow.core.sim;

import com.devscafe.citymustgrow.core.kernel.SimRandom;

/** Helpers to turn fractional expected amounts into whole items without losing the fraction. */
final class Quantities {

    private Quantities() {
    }

    /** {@code floor(expected)}, plus one more with probability equal to the fractional part. */
    static long stochasticRound(double expected, SimRandom random) {
        double whole = Math.floor(expected);
        return (long) whole + (random.chance(expected - whole) ? 1 : 0);
    }

    /** Number of successes among {@code trials} independent draws with the given probability. */
    static int successes(long trials, double probability, SimRandom random) {
        int count = 0;
        for (long i = 0; i < trials; i++) {
            count += random.chance(probability) ? 1 : 0;
        }
        return count;
    }
}
