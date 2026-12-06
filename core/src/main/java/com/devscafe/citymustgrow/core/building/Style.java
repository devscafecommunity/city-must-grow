package com.devscafe.citymustgrow.core.building;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Landscape;
import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/**
 * A building style from a data pack (R2.13): how a village of its {@code landscapes} dresses the
 * templates it builds. {@code replace} swaps one block for another everywhere (oak planks for
 * jungle planks, keeping their shape); {@code random} then picks, for each block of a kind, one of
 * several by weight (a vanilla random-block processor: some cobblestone mossy); {@code weathering}
 * lets the village's buildings age as it does ({@link Weathering}, R2.14).
 */
public record Style(ResourceId id, Set<Landscape> landscapes, Map<ResourceId, ResourceId> replace,
                    Map<ResourceId, Map<ResourceId, Integer>> random, boolean weathering) {

    public Style {
        Objects.requireNonNull(id, "id");
        landscapes = landscapes.isEmpty() ? Set.of() : Set.copyOf(EnumSet.copyOf(landscapes));
        replace = Map.copyOf(new TreeMap<>(replace));
        var weighted = new TreeMap<ResourceId, Map<ResourceId, Integer>>();
        random.forEach((block, choices) -> {
            if (choices.values().stream().anyMatch(weight -> weight < 0)) {
                throw new IllegalArgumentException("style " + id + ": negative weight for " + block);
            }
            if (choices.values().stream().mapToInt(Integer::intValue).sum() > 0) {
                weighted.put(block, Map.copyOf(new TreeMap<>(choices)));
            }
        });
        random = Map.copyOf(weighted);
    }

    /** The block this style puts where the template has {@code block}; {@code noise} picks among random choices. */
    public ResourceId block(ResourceId block, long noise) {
        var swapped = replace.getOrDefault(block, block);
        var choices = random.get(swapped);
        if (choices == null) {
            return swapped;
        }
        var ordered = new TreeMap<>(choices);
        int total = ordered.values().stream().mapToInt(Integer::intValue).sum();
        long pick = Math.floorMod(noise, total);
        for (var choice : ordered.entrySet()) {
            pick -= choice.getValue();
            if (pick < 0) {
                return choice.getKey();
            }
        }
        return swapped;
    }
}
