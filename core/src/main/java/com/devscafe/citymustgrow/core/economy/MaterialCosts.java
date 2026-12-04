package com.devscafe.citymustgrow.core.economy;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Map;
import java.util.TreeMap;

/**
 * What building blocks cost in raw village resources, per item ({@code oak_planks} costs a
 * quarter of any log). Items without a cost (glass, beds, decoration) are free: the village is
 * assumed to make or find them.
 */
public record MaterialCosts(Map<ResourceId, Map<MaterialKey, Double>> perItem) {

    public static final MaterialCosts NONE = new MaterialCosts(Map.of());

    public MaterialCosts {
        perItem = Map.copyOf(perItem);
    }

    /** Total raw cost of a bill of items, each material rounded up to whole units. */
    public Map<MaterialKey, Long> costOf(Map<ResourceId, Long> items) {
        var exact = new TreeMap<MaterialKey, Double>();
        new TreeMap<>(items).forEach((item, count) -> perItem.getOrDefault(item, Map.of())
                .forEach((material, each) -> exact.merge(material, each * count, Double::sum)));
        var rounded = new TreeMap<MaterialKey, Long>();
        exact.forEach((material, amount) -> rounded.put(material, (long) Math.ceil(amount - 1e-9)));
        rounded.values().removeIf(amount -> amount == 0);
        return rounded;
    }
}
