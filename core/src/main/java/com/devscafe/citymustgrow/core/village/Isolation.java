package com.devscafe.citymustgrow.core.village;

import java.util.List;
import java.util.Objects;

/**
 * How remote a village the world generates stands (playtest 2026-12-20: the user asked for set rules
 * in place of luck): the straight-line distance to its nearest neighbour, as far as the
 * {@code reach} looked, and how many others stand within {@link #CROWD_REACH}. Read from the seed,
 * where the world would put its villages, never from what is generated: the same village is as
 * remote whoever finds it first, and the look reaches past any render distance.
 *
 * @param nearest blocks to the nearest other village (the reach, if none was within it)
 * @param crowd   other villages within {@link #CROWD_REACH} blocks
 */
public record Isolation(int nearest, int crowd) {

    /** Blocks round a village within which its neighbours make it a crowded place. */
    public static final int CROWD_REACH = 768;

    /**
     * How much a crowd weighs on remoteness, in hundredths of the nearest distance, by how many
     * neighbours stand round (each row: from this many on). A lone village is a quarter more remote
     * than its nearest neighbour says; a village among many, less.
     */
    private static final List<Weight> CROWD_WEIGHTS = List.of(new Weight(0, 125), new Weight(2, 100), new Weight(4, 85),
            new Weight(6, 70));

    private record Weight(int from, int percent) {
    }

    /** A place on the world's map, in block columns. */
    public record Spot(int x, int z) {

        long distanceSquared(Spot other) {
            long dx = (long) x - other.x;
            long dz = (long) z - other.z;
            return dx * dx + dz * dz;
        }
    }

    public Isolation {
        if (nearest < 0 || crowd < 0) {
            throw new IllegalArgumentException("no negative distance or crowd: " + nearest + ", " + crowd);
        }
    }

    /**
     * The isolation of the village at {@code here} among {@code others} (any order, itself among them
     * or not), looked at up to {@code reach} blocks away.
     */
    public static Isolation of(Spot here, List<Spot> others, int reach) {
        Objects.requireNonNull(here, "here");
        if (reach <= 0) {
            throw new IllegalArgumentException("the reach must be positive: " + reach);
        }
        long nearest = (long) reach * reach;
        long crowdReach = (long) CROWD_REACH * CROWD_REACH;
        int crowd = 0;
        for (var other : others) {
            long d = here.distanceSquared(other);
            if (d == 0) {
                continue;
            }
            nearest = Math.min(nearest, d);
            if (d <= crowdReach) {
                crowd++;
            }
        }
        return new Isolation((int) Math.floor(Math.sqrt((double) nearest)), crowd);
    }

    /**
     * One measure of how remote the village is, in blocks: its nearest neighbour's distance, weighed
     * by the crowd round it ({@link #CROWD_WEIGHTS}). Never smaller for a farther neighbour or a
     * smaller crowd.
     */
    public int remoteness() {
        int percent = CROWD_WEIGHTS.getFirst().percent();
        for (var weight : CROWD_WEIGHTS) {
            if (crowd >= weight.from()) {
                percent = weight.percent();
            }
        }
        return (int) ((long) nearest * percent / 100);
    }
}
