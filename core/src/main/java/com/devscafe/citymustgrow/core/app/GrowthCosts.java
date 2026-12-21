package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.building.Blueprint;
import com.devscafe.citymustgrow.core.building.BuildingType;
import com.devscafe.citymustgrow.core.economy.MaterialCosts;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiFunction;

/**
 * What a building of a type costs a village, in units of material, as it weighs its needs
 * (R2.12): the cost of the type as the village would draw it ({@link VillageDesigns#typical}), not
 * of the very design its next lot would get. Weighing drew every type afresh each time the village
 * built (its next lot, its next seed), which was most of what a village's growth cost (formula das
 * vilas §8: ten of fifteen seconds of a capital's dry run); a typical design is drawn once per
 * palette and its cost kept.
 */
public final class GrowthCosts {

    /** Costs kept, at most: a type and palette each. */
    static final int KEPT = 512;

    private static final Map<String, Long> COSTS = new LinkedHashMap<>(KEPT, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Long> eldest) {
            return size() > KEPT;
        }
    };

    private GrowthCosts() {
    }

    /**
     * Units of material a {@code type} costs {@code village} ({@code costs}), its blueprint dressed
     * for it by {@code dressed}; 0 without one.
     */
    public static long units(Village village, BuildingType type, BiFunction<ResourceId, Village, Optional<Blueprint>> dressed,
                             MaterialCosts costs) {
        var typical = VillageDesigns.typical(village, type);
        if (typical.isPresent()) {
            // A design the generator drew is dressed in nothing but its own palette: its cost is the same for any village.
            String key = typical.get() + "@" + System.identityHashCode(costs);
            synchronized (COSTS) {
                var known = COSTS.get(key);
                if (known != null) {
                    return known;
                }
            }
            long units = dressed.apply(typical.get(), village).map(found -> units(found, costs)).orElse(0L);
            synchronized (COSTS) {
                COSTS.put(key, units);
            }
            return units;
        }
        return VillageGrowth.templateFor(village, type)
                .flatMap(template -> dressed.apply(template, village))
                .map(found -> units(found, costs))
                .orElse(0L);
    }

    static long units(Blueprint blueprint, MaterialCosts costs) {
        return costs.costOf(blueprint.bill()).values().stream().mapToLong(Long::longValue).sum();
    }
}
