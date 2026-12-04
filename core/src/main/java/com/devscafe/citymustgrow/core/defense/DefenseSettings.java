package com.devscafe.citymustgrow.core.defense;

/**
 * Tunables of a village's defense, in blocks and game ticks.
 *
 * @param sightRadius            how far villagers and guards notice a hostile
 * @param relayRadius            how far a warning carries from one villager (or guard) to the next
 * @param dangerRadius           a hostile this close puts a villager (or the rally point) in danger
 * @param threatMemoryTicks      how long a reported threat stays known without a new report
 * @param squadThreshold         from this many known threats on, guards muster before attacking
 * @param musterRadius           a squad is gathered when every member is this close to its muster point
 * @param alarmTicks             how long the alarm lasts after the bell (or the end of a raid)
 * @param utilityRange           distance at which proximity stops adding to a guard's utility
 * @param watchtowerSightRadius  how far a watchtower sees; a hostile it spots warns the whole
 *                               village at once, with no relay needed
 * @param reinforceRadius        neighbouring villages this close (center to center) lend guards to a
 *                               village in trouble ({@link Reinforcements})
 */
public record DefenseSettings(int sightRadius, int relayRadius, int dangerRadius, long threatMemoryTicks,
                              int squadThreshold, int musterRadius, long alarmTicks, int utilityRange,
                              int watchtowerSightRadius, int reinforceRadius) {

    public static DefenseSettings defaults() {
        return new DefenseSettings(16, 12, 8, 200, 2, 5, 600, 64, 40, 160);
    }
}
