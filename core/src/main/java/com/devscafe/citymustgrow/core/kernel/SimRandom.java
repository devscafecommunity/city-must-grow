package com.devscafe.citymustgrow.core.kernel;

/**
 * Deterministic, persistable random stream (SplitMix64).
 *
 * <p>The algorithm is fixed and owned by the mod, so a given seed yields the same sequence on
 * every JVM and every save/load cycle. The whole state is a single {@code long}, which makes it
 * trivial to store in NBT and restore with {@link #fromState(long)}.
 *
 * <p>Not thread-safe: each simulation stream (one per village) owns its instance.
 */
public final class SimRandom {

    private static final long GOLDEN_GAMMA = 0x9E3779B97F4A7C15L;
    private static final double DOUBLE_UNIT = 0x1.0p-53;

    private long state;

    private SimRandom(long state) {
        this.state = state;
    }

    public static SimRandom seeded(long seed) {
        return new SimRandom(mix64(seed));
    }

    public static SimRandom fromState(long state) {
        return new SimRandom(state);
    }

    /** Current internal state, suitable for persistence. */
    public long state() {
        return state;
    }

    /**
     * Derives an independent child stream identified by {@code salt}. Does not advance this
     * stream, so the same parent state and salt always yield the same child.
     */
    public SimRandom fork(long salt) {
        return new SimRandom(mix64(state ^ mix64(salt + GOLDEN_GAMMA)));
    }

    public long nextLong() {
        state += GOLDEN_GAMMA;
        return mix64(state);
    }

    /** Uniform integer in {@code [0, bound)}, without modulo bias. */
    public int nextInt(int bound) {
        if (bound <= 0) {
            throw new IllegalArgumentException("bound must be positive: " + bound);
        }
        int bits;
        int value;
        do {
            bits = nextBits31();
            value = bits % bound;
        } while (bits - value + (bound - 1) < 0); // overflow = draw in the biased tail
        return value;
    }

    /** Uniform double in {@code [0, 1)}. */
    public double nextDouble() {
        return (nextLong() >>> 11) * DOUBLE_UNIT;
    }

    /** {@code true} with the given probability (clamped to {@code [0, 1]}). */
    public boolean chance(double probability) {
        return nextDouble() < probability;
    }

    private int nextBits31() {
        return (int) (nextLong() >>> 33);
    }

    private static long mix64(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}
