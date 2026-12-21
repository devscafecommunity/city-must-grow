package com.devscafe.citymustgrow.core.formation;

/**
 * Where one soldier stands and what he does there.
 *
 * @param id         the soldier's
 * @param troopClass his class
 * @param at         his place in the formation
 * @param facing     the way he faces there (Minecraft's yaw)
 * @param stance     his class's orders
 */
public record Post(String id, TroopClass troopClass, Point at, double facing, Stance stance) {
}
