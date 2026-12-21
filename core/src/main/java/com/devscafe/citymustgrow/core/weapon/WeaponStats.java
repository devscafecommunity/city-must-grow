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
}
