package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.core.kernel.SimRandom;

/**
 * The steps a structure is decided in. Each draws from a random stream of its own, forked from the
 * recipe's seed by its {@link #salt} (fixed for good, never the ordinal): what a later step draws,
 * or a new step, never moves what an earlier one decided.
 */
public enum Phase {
    /** What is asked for: the size, the beds. */
    PROGRAM(0x50524F47L),
    /** The box, the walls' height, the roof. */
    MASSING(0x4D415353L),
    /** The front and its door. */
    FACADE(0x46414341L),
    /** The furniture. */
    INTERIOR(0x494E5445L),
    /** The stairs to an upper floor. */
    STAIRS(0x53544149L),
    /** The checks on the cells. */
    VOXEL(0x564F5845L),
    /** What it costs. */
    BUDGET(0x42554447L),
    /** What dresses the house once its shape is settled: the chimney, the bushes at its foot. */
    TRIM(0x5452494DL),
    /** What furnishes the rooms once the house stands: the hearth, the table, the chests, the rugs ({@link Furnishing}). */
    FURNISHING(0x4655524EL);

    private final long salt;

    Phase(long salt) {
        this.salt = salt;
    }

    /** This step's stream for a structure of {@code seed}. */
    public SimRandom random(long seed) {
        return SimRandom.seeded(seed).fork(salt);
    }
}
