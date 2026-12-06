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
 * @param limits                 caps that keep one village's defense cheap and calm ({@link Limits})
 * @param healing                the cleric's range, pace, safety and cost ({@link Healing})
 */
public record DefenseSettings(int sightRadius, int relayRadius, int dangerRadius, long threatMemoryTicks,
                              int squadThreshold, int musterRadius, long alarmTicks, int utilityRange,
                              int watchtowerSightRadius, int reinforceRadius, Limits limits, Healing healing) {

    /**
     * @param leashRadius   guards never chase beyond this distance from the rally point: a threat farther
     *                      out is left alone and they return to the village (R3.4)
     * @param maxHostiles   at most this many hostiles (the nearest to the rally point) are reacted to in
     *                      one step, so a mob farm or a stampede cannot cost unbounded work (R3.16)
     * @param maxRelayHops  a warning is passed on at most this many times from whoever saw the hostile (R3.2)
     */
    public record Limits(int leashRadius, int maxHostiles, int maxRelayHops) {

        public static final Limits DEFAULT = new Limits(96, 32, 6);

        public Limits {
            if (leashRadius < 1 || maxHostiles < 1 || maxRelayHops < 0) {
                throw new IllegalArgumentException("limits must be positive (hops may be zero)");
            }
        }
    }

    /** With the default {@link Healing}. */
    public DefenseSettings(int sightRadius, int relayRadius, int dangerRadius, long threatMemoryTicks,
                           int squadThreshold, int musterRadius, long alarmTicks, int utilityRange,
                           int watchtowerSightRadius, int reinforceRadius, Limits limits) {
        this(sightRadius, relayRadius, dangerRadius, threatMemoryTicks, squadThreshold, musterRadius, alarmTicks,
                utilityRange, watchtowerSightRadius, reinforceRadius, limits, Healing.defaults());
    }

    /** With the default {@link Limits}. */
    public DefenseSettings(int sightRadius, int relayRadius, int dangerRadius, long threatMemoryTicks,
                           int squadThreshold, int musterRadius, long alarmTicks, int utilityRange,
                           int watchtowerSightRadius, int reinforceRadius) {
        this(sightRadius, relayRadius, dangerRadius, threatMemoryTicks, squadThreshold, musterRadius, alarmTicks,
                utilityRange, watchtowerSightRadius, reinforceRadius, Limits.DEFAULT);
    }

    public static DefenseSettings defaults() {
        return new DefenseSettings(16, 12, 8, 200, 2, 5, 600, 64, 40, 160);
    }
}
