package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.building.BuildingType;
import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.rules.VillageMetrics;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.ToIntFunction;
import java.util.function.ToLongFunction;

/**
 * How a village ranks what it could build (R2.12): by need first, then by cost. Each building type's
 * score is its urgency (priority plus the urgency rule), less {@link #COST_WEIGHT} per unit of
 * material it costs (at most {@link #MOST_COST_PENALTY}, so cost breaks near ties but never turns
 * the data pack's priorities around), plus {@link #COMMITMENT} for the building the village was
 * already set on (hysteresis: a village saving for a farm does not switch to a house because the
 * house's urgency crept past it by a hair, and back the next day). Pure: the cost of each type
 * comes from the caller.
 */
public final class GrowthPriorities {

    /** Urgency points one unit of material weighs. */
    public static final double COST_WEIGHT = 0.05;
    /** The most cost takes off a building's urgency. */
    public static final double MOST_COST_PENALTY = 10;
    /** What sticking to the building already chosen is worth. */
    public static final double COMMITMENT = 8;

    /**
     * Every type with why it ranks where it does; {@link #wanted()} if it may be built now: its
     * condition holds, the village has reached its level ({@code unlocked}) and has the cartographer
     * it asks for.
     */
    public record Ranked(BuildingType type, boolean holds, boolean unlocked, boolean cartographerReady, double urgency,
                         long cost, boolean committed, double score) {

        public boolean wanted() {
            return holds && unlocked && cartographerReady;
        }
    }

    private GrowthPriorities() {
    }

    /** Every type ranked: the wanted ones first, best score first (then by id), then the rest. */
    public static List<Ranked> rank(Village village, List<BuildingType> types, Diet diet, ToIntFunction<Village> cartographer,
                                    ToLongFunction<BuildingType> cost, Optional<ResourceId> committed) {
        var metrics = VillageMetrics.of(village, diet);
        int level = cartographer.applyAsInt(village);
        return types.stream()
                .map(type -> {
                    boolean holds = type.when().test(metrics);
                    boolean unlocked = village.level() >= type.level();
                    boolean ready = type.requiresCartographerLevel() == 0 || level >= type.requiresCartographerLevel();
                    double urgency = type.urgencyFor(metrics);
                    long units = Math.max(0, cost.applyAsLong(type));
                    boolean sticking = committed.filter(type.id()::equals).isPresent();
                    double score = urgency - Math.min(MOST_COST_PENALTY, units * COST_WEIGHT) + (sticking ? COMMITMENT : 0);
                    return new Ranked(type, holds, unlocked, ready, urgency, units, sticking, score);
                })
                .sorted(Comparator.comparing((Ranked ranked) -> !ranked.wanted())
                        .thenComparingDouble(ranked -> -ranked.score())
                        .thenComparing(ranked -> ranked.type().id()))
                .toList();
    }
}
