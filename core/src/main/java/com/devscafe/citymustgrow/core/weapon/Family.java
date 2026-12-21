package com.devscafe.citymustgrow.core.weapon;

import java.util.List;

/**
 * A family of weapons: which slots it has, how it is held, and the numbers its weapons start from.
 *
 * @param minMassGrams the historical lower limit: below it a combination is refused
 * @param maxMassGrams the historical upper limit: above it a combination is refused
 * @param damage      attack damage of a plain weapon of the family
 * @param speed       attacks per second of a well balanced one
 * @param durability  uses of a plain one
 * @param balanceCm   where its point of balance sits on a good weapon, in cm beyond the guard (or the
 *                    leading hand)
 * @param balancePenalty the share of speed lost for each cm the balance sits further out
 * @param hand        hafted weapons: where the leading hand holds the shaft, as a share of its length
 *                    from the butt (weapons with a guard are held at the guard)
 * @param headExtends whether the head lengthens the weapon (a spear's) or sits on the shaft's end (an axe's)
 * @param frame       the icon frame its part layers are drawn on (families of one frame share layers)
 */
public record Family(String id, List<Slot> slots, Hold hold, int minMassGrams, int maxMassGrams, double damage,
                     double speed, int durability, double balanceCm, double balancePenalty, double hand,
                     boolean headExtends, String frame) {

    public Family {
        slots = List.copyOf(slots);
        if (!slots.contains(Slot.HEAD) || !slots.contains(Slot.GRIP)) {
            throw new IllegalArgumentException("family " + id + " needs at least a head and a grip");
        }
        if (minMassGrams <= 0 || maxMassGrams < minMassGrams) {
            throw new IllegalArgumentException("family " + id + " has no mass limits");
        }
    }

    public boolean guarded() {
        return slots.contains(Slot.GUARD);
    }
}
