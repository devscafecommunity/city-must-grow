package com.devscafe.citymustgrow.core.weapon;

import java.util.List;
import java.util.Optional;

/**
 * One part of a weapon: a blade or head, a guard, a grip or shaft, a pommel.
 *
 * @param families the families it fits; empty for any that has its slot
 * @param tags     what it is ({@code heavy_head}, {@code two_hand_shaft}, {@code axe}...)
 * @param requires tags the weapon's other parts must carry between them (a heavy head asks a
 *                 two-handed shaft)
 * @param massGrams its mass in iron, in grams
 * @param lengthCm  its length along the weapon, in centimetres
 * @param damage    the kind of hit it gives the weapon (heads only)
 * @param damageMultiplier what it does to the family's damage
 * @param speedMultiplier  what it does to the family's speed
 */
public record Part(String id, Slot slot, List<String> families, List<String> tags, List<String> requires,
                   int massGrams, int lengthCm, Optional<DamageKind> damage, double damageMultiplier,
                   double speedMultiplier) {

    public Part {
        families = List.copyOf(families);
        tags = List.copyOf(tags);
        requires = List.copyOf(requires);
        if (massGrams <= 0 || lengthCm <= 0) {
            throw new IllegalArgumentException("part " + id + " needs a mass and a length");
        }
    }

    /** Whether it is of metal: its mass follows the weapon's material. Grips and shafts are wood. */
    public boolean metal() {
        return slot != Slot.GRIP;
    }

    public boolean fits(String family) {
        return families.isEmpty() || families.contains(family);
    }
}
