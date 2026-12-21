package com.devscafe.citymustgrow.core.weapon;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

/**
 * A weapon: its family, the part in each slot, material, quality, who made it and the seed of the
 * small differences of its making. This is all a stack carries; everything else is computed.
 */
public record WeaponRecipe(String family, Map<Slot, String> parts, String material, String quality, String maker,
                           long variation) {

    public WeaponRecipe {
        var copy = new EnumMap<Slot, String>(Slot.class);
        parts.forEach((slot, id) -> {
            if (id != null && !id.isEmpty()) {
                copy.put(slot, id);
            }
        });
        parts = Collections.unmodifiableMap(copy);
        maker = maker == null ? "" : maker;
    }

    /** A recipe from the four slots; an empty id leaves the slot out. */
    public static WeaponRecipe of(String family, String head, String guard, String grip, String pommel, String material,
                                  String quality, String maker, long variation) {
        var parts = new EnumMap<Slot, String>(Slot.class);
        parts.put(Slot.HEAD, head);
        parts.put(Slot.GUARD, guard);
        parts.put(Slot.GRIP, grip);
        parts.put(Slot.POMMEL, pommel);
        return new WeaponRecipe(family, parts, material, quality, maker, variation);
    }

    public Optional<String> part(Slot slot) {
        return Optional.ofNullable(parts.get(slot));
    }

    /** The slot's part id, or empty text. */
    public String partOrNone(Slot slot) {
        return parts.getOrDefault(slot, "");
    }

    public WeaponRecipe withVariation(long seed) {
        return new WeaponRecipe(family, parts, material, quality, maker, seed);
    }

    public WeaponRecipe madeBy(String who) {
        return new WeaponRecipe(family, parts, material, quality, who, variation);
    }
}
