package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.rules.LevelLadder;
import com.devscafe.citymustgrow.core.rules.LevelRule;
import com.devscafe.citymustgrow.core.rules.Metrics;
import com.devscafe.citymustgrow.core.rules.VillageMetrics;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.TreeMap;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;

/**
 * How a village rises through its levels ({@link LevelLadder}): when it shows everything the next
 * level asks, it rises, for good, and writes it in its chronicle. A level's requirements read the
 * village's own metrics ({@link VillageMetrics}) and a few facts only the world knows
 * ({@link #GUARDS}, {@link #WALL_CLOSED}), which whoever watches the world hands in.
 */
public final class VillageProgress {

    /** How many guards serve the village. */
    public static final String GUARDS = "guards";
    /** 1 when the village's wall, of the style of its level, has no column left to build; else 0. */
    public static final String WALL_CLOSED = "wall_closed";
    /** The world's facts for a village nobody is looking at: no guards, no wall. */
    public static final Metrics NOTHING_SEEN = Metrics.of(Map.of(GUARDS, 0.0, WALL_CLOSED, 0.0));
    /** Chronicle key: the village rose; the amount is its new level. */
    public static final String LEVEL_UP = "level_up";

    private VillageProgress() {
    }

    /** The world's facts about a village, each looked up only when a requirement reads it. */
    public static Metrics seen(IntSupplier guards, BooleanSupplier wallClosed) {
        return new Metrics() {
            @Override
            public double value(String name) {
                return switch (name) {
                    case GUARDS -> guards.getAsInt();
                    case WALL_CLOSED -> wallClosed.getAsBoolean() ? 1 : 0;
                    default -> throw new IllegalArgumentException("unknown metric: " + name);
                };
            }

            @Override
            public boolean knows(String name) {
                return NOTHING_SEEN.knows(name);
            }
        };
    }

    /** Whether a level's requirement can read this metric. */
    public static boolean isKnown(String metric) {
        return VillageMetrics.isKnown(metric) || NOTHING_SEEN.knows(metric);
    }

    /**
     * Raises the village as far as it has earned (a village founded big, or loaded from an older
     * save, climbs several levels at once). The level it reached, if it rose.
     */
    public static OptionalInt advance(Village village, LevelLadder ladder, Diet diet, Metrics world) {
        var metrics = VillageMetrics.of(village, diet).orElse(world);
        int before = village.level();
        var next = ladder.above(village.level());
        while (next.isPresent() && next.get().met(metrics)) {
            village.raiseLevel(next.get().level());
            village.life().chronicle().record(GameTime.day(village.simulatedUntil()), LEVEL_UP, village.level());
            next = ladder.above(village.level());
        }
        return village.level() > before ? OptionalInt.of(village.level()) : OptionalInt.empty();
    }

    /** What the village still lacks for its next level; empty at the top of the ladder. */
    public static List<LevelRule.Requirement> missing(Village village, LevelLadder ladder, Diet diet, Metrics world) {
        var metrics = VillageMetrics.of(village, diet).orElse(world);
        return ladder.above(village.level()).map(rule -> rule.missing(metrics)).orElse(List.of());
    }

    /**
     * One thing the next level asks, and whether the village shows it. When it is plainly
     * {@code metric >= n}, {@code metric} names what is counted, {@code have} what it is worth now
     * and {@code want} the least asked; otherwise {@code metric} is empty and only the text says it.
     */
    public record Goal(LevelRule.Requirement requirement, boolean met, String metric, double have, double want) {

        public boolean counted() {
            return !metric.isEmpty();
        }
    }

    /** Everything the village's next level asks, met or not, in the order written; empty at the top of the ladder. */
    public static List<Goal> goals(Village village, LevelLadder ladder, Diet diet, Metrics world) {
        var metrics = VillageMetrics.of(village, diet).orElse(world);
        return ladder.above(village.level()).map(LevelRule::requires).orElse(List.of()).stream()
                .map(requirement -> {
                    boolean met = requirement.condition().test(metrics);
                    return requirement.asks()
                            .map(asked -> new Goal(requirement, met, asked.metric(), metrics.value(asked.metric()), asked.atLeast()))
                            .orElseGet(() -> new Goal(requirement, met, "", 0, 0));
                })
                .toList();
    }

    /** What each metric a requirement reads is worth now, for whoever explains why the village has not risen. */
    public static Map<String, Double> readings(Village village, LevelRule.Requirement requirement, Diet diet, Metrics world) {
        var metrics = VillageMetrics.of(village, diet).orElse(world);
        var values = new TreeMap<String, Double>();
        requirement.condition().variables().forEach(name -> values.put(name, metrics.value(name)));
        return values;
    }
}
