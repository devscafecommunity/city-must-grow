package com.devscafe.citymustgrow.core.village;

import java.util.List;
import java.util.Objects;

/**
 * The level a village the world generates is born at, from how remote it stands ({@link Isolation}),
 * by set rules and not by luck (playtest 2026-12-20): a hamlet where villages crowd, a capital (the
 * seat of a kingdom) where one stands alone. Three tables:
 *
 * <ol>
 *   <li>{@link #bands}: from what remoteness on (blocks) a village is born at what level;</li>
 *   <li>{@link #jitter}: what the world's seed nudges it by (a draw from 0 to 99 per village:
 *       mostly nothing, sometimes a level up or down), so two equally remote villages may differ;</li>
 *   <li>{@link #RADII}: no village grows past half the way to its nearest neighbour (decision
 *       formula-das-vilas §6.2), whatever the bands say.</li>
 * </ol>
 *
 * <p>Pure and deterministic: the same isolation and draw give the same level. A farther neighbour
 * or a thinner crowd never lowers it, for any draw, and so never lowers the expected level either.
 */
public record IsolationLevels(List<Band> bands, List<Nudge> jitter) {

    /** From {@code from} blocks of remoteness on, a village is born at {@code level}. */
    public record Band(int from, int level) {
    }

    /** Draws below {@code below} (0-100, after the rows before) move the level by {@code by}. */
    public record Nudge(int below, int by) {
    }

    /**
     * The rules the mod ships, set by the spread of remoteness measured on a real seed (decision
     * geracao-de-vilas §11): crowded villages stay hamlets; villages from 470 blocks of remoteness,
     * towns from 620, walled towns from 820, cities from 1000, and a capital (the seat of a kingdom)
     * from 1500, a village with nothing within 1200 blocks; one village in five a level lower than
     * its band, one in five a level higher. On a real seed, some 30 % hamlets, 20 % villages, 18 %
     * towns, 13 % walled towns, 10 % cities and 5 % capitals.
     */
    public static final IsolationLevels DEFAULT = new IsolationLevels(
            List.of(new Band(0, VillageLevel.HAMLET), new Band(470, VillageLevel.VILLAGE), new Band(620, VillageLevel.TOWN),
                    new Band(820, VillageLevel.WALLED_TOWN), new Band(1_000, VillageLevel.CITY), new Band(1_500, VillageLevel.CAPITAL)),
            List.of(new Nudge(20, -1), new Nudge(80, 0), new Nudge(100, 1)));

    /**
     * How far round its center a village of each level reaches at most, in blocks (measured, with
     * room to spare: decision formula-das-vilas §6.2), from the hamlet up.
     */
    static final List<Integer> RADII = List.of(20, 32, 36, 50, 56, 85);

    private static final int DRAWS = 100;

    /** The blocks a village of each level takes round its hall, from the hamlet to the capital. */
    public static List<Integer> radii() {
        return RADII;
    }

    public IsolationLevels {
        bands = List.copyOf(bands);
        jitter = List.copyOf(jitter);
        if (bands.isEmpty() || bands.getFirst().from() != 0) {
            throw new IllegalArgumentException("the bands must start at 0 blocks: " + bands);
        }
        for (int i = 1; i < bands.size(); i++) {
            if (bands.get(i).from() <= bands.get(i - 1).from() || bands.get(i).level() < bands.get(i - 1).level()) {
                throw new IllegalArgumentException("the bands must rise with remoteness: " + bands);
            }
        }
        if (jitter.isEmpty() || jitter.getLast().below() != DRAWS) {
            throw new IllegalArgumentException("the jitter must cover every draw up to " + DRAWS + ": " + jitter);
        }
    }

    /** The level a village of {@code isolation} is born at, for the world's {@code draw} for it (any long). */
    public int level(Isolation isolation, long draw) {
        Objects.requireNonNull(isolation, "isolation");
        return bounded(band(isolation.remoteness()) + nudge((int) Math.floorMod(draw, (long) DRAWS)), isolation.nearest());
    }

    /** The odds of each level, the hamlet's first, for a village of {@code isolation}. */
    public List<Double> odds(Isolation isolation) {
        var odds = new double[VillageLevel.CAPITAL];
        for (int draw = 0; draw < DRAWS; draw++) {
            odds[level(isolation, draw) - 1] += 1.0 / DRAWS;
        }
        return java.util.Arrays.stream(odds).map(odd -> Math.round(odd * 1e6) / 1e6).boxed().toList();
    }

    /** The level a village of {@code isolation} is born at on average over the seed's draws. */
    public double expected(Isolation isolation) {
        long sum = 0;
        for (int draw = 0; draw < DRAWS; draw++) {
            sum += level(isolation, draw);
        }
        return (double) sum / DRAWS;
    }

    /** Whether a village of {@code level} fits within half the way to a neighbour {@code nearest} blocks off. */
    public static boolean fits(int level, int nearest) {
        return 2L * RADII.get(Math.clamp(level, VillageLevel.HAMLET, VillageLevel.CAPITAL) - 1) <= nearest;
    }

    private int band(int remoteness) {
        int level = bands.getFirst().level();
        for (var band : bands) {
            if (remoteness >= band.from()) {
                level = band.level();
            }
        }
        return level;
    }

    private int nudge(int draw) {
        return jitter.stream().filter(row -> draw < row.below()).findFirst().map(Nudge::by).orElse(0);
    }

    /** Within hamlet and capital, and no higher than fits by the nearest neighbour (never below a hamlet). */
    private static int bounded(int level, int nearest) {
        int top = Math.clamp(level, VillageLevel.HAMLET, VillageLevel.CAPITAL);
        while (top > VillageLevel.HAMLET && !fits(top, nearest)) {
            top--;
        }
        return top;
    }
}
