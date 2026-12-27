package com.devscafe.citymustgrow.core.bow;

/**
 * A bowstring (decision {@code arco-e-flecheiro}, phase 2): what it is made of changes how much of
 * the stave's own power reaches the arrow and how many draws it survives, same as a weapon's
 * material changes a blade's ({@code core.weapon.Material}). Phase 2 hands these straight from the
 * string's own kind, hardcoded, the way the three woods were in phase 1; a data pack of
 * {@code bow_string/*.json} files is phase 2.5's.
 *
 * @param power       multiplies the stave's own power (1 leaves it be)
 * @param durability  multiplies the stave's own durability (1 leaves it be)
 */
public record BowString(String id, double power, double durability) {

    public BowString {
        if (power <= 0) {
            throw new IllegalArgumentException("bow string " + id + " has no power");
        }
        if (durability <= 0) {
            throw new IllegalArgumentException("bow string " + id + " has no durability");
        }
    }
}
