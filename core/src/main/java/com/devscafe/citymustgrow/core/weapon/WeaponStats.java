package com.devscafe.citymustgrow.core.weapon;

/**
 * What a recipe comes to.
 *
 * @param attackDamage total damage of a hit
 * @param attackSpeed  attacks per second
 * @param reach        blocks added to (or taken from) the arm's reach
 * @param massGrams    the whole weapon
 * @param lengthCm     the whole weapon
 * @param balanceCm    the point of balance, in cm beyond the guard or the leading hand
 * @param durability   uses
 * @param damage       the kind of hit
 * @param hold         how it is held
 */
public record WeaponStats(double attackDamage, double attackSpeed, double reach, int massGrams, int lengthCm,
                          double balanceCm, int durability, DamageKind damage, Hold hold) {

    /**
     * Whether it is levelled for the charge, set in rest as a lance is: a pole weapon that thrusts.
     * A halberd's cut is swung and a sword's thrust is a blow of the arm; neither is carried by a run.
     */
    public boolean levelled() {
        return hold == Hold.POLE && damage == DamageKind.PIERCE;
    }
}
