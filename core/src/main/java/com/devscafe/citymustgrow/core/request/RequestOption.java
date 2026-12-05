package com.devscafe.citymustgrow.core.request;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * One thing a villager of a profession makes on request: the {@code item} it hands back, enchanted,
 * the real {@code materials} the player hands over for it (consumed), the villager level it takes
 * and {@code vanillaBase}, the base emerald cost of the equivalent trade in vanilla (the trade
 * costs this plus the enchantment levels, at most 64 emeralds).
 */
public record RequestOption(ResourceId item, Map<ResourceId, Integer> materials, int minLevel, int vanillaBase) {

    /** The highest villager level there is. */
    public static final int MAX_LEVEL = 5;

    public RequestOption {
        Objects.requireNonNull(item, "item");
        if (minLevel < 1 || minLevel > MAX_LEVEL) {
            throw new IllegalArgumentException("min_level must be within 1.." + MAX_LEVEL + " for " + item);
        }
        if (vanillaBase < 0 || vanillaBase > 64) {
            throw new IllegalArgumentException("vanilla_base must be within 0..64 for " + item);
        }
        var copy = new TreeMap<ResourceId, Integer>();
        materials.forEach((material, count) -> {
            if (count == null || count < 1 || count > 64) {
                throw new IllegalArgumentException("a material count must be within 1..64 for " + item);
            }
            copy.put(material, count);
        });
        if (copy.isEmpty()) {
            throw new IllegalArgumentException("a request needs materials: " + item);
        }
        materials = Collections.unmodifiableMap(copy);
    }
}
