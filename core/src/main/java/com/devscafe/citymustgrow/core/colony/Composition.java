package com.devscafe.citymustgrow.core.colony;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Collections;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * What a colony expedition carries (R2.28), besides its settlers: guards (people too, taken from
 * the origin's population), pack llamas (they carry the kit, nothing more) and the kit itself:
 * days of food for everybody and some building materials.
 *
 * @param guards    people who guard the settlers
 * @param llamas    pack animals
 * @param foodDays  days of food for every person
 * @param materials building materials the colony starts with
 */
public record Composition(int guards, int llamas, int foodDays, NavigableMap<ResourceId, Long> materials) {

    public static final Composition DEFAULT = new Composition(1, 2, 6,
            new TreeMap<>(Map.of(ResourceId.parse("oak_log"), 32L, ResourceId.parse("cobblestone"), 32L)));

    public Composition {
        if (guards < 0 || llamas < 0 || foodDays < 0 || materials.values().stream().anyMatch(n -> n < 0)) {
            throw new IllegalArgumentException("a composition is not negative");
        }
        materials = Collections.unmodifiableNavigableMap(new TreeMap<>(materials));
    }
}
