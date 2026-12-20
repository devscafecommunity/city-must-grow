package com.devscafe.citymustgrow.core.bandit;

/**
 * The {@code bandits} section of the server config (decision bandidos-e-desvantagem §6).
 *
 * @param enabled          off: no encounter, no hideout raised, no raid
 * @param graceDays        a player's first days of play are spared
 * @param cooldownTicks    after an encounter, none for this long
 * @param mostPerDay       at most this many encounters a player a day
 * @param basePermille     the chance of an encounter at each check, before its factors, in thousandths
 * @param maxChancePermille the chance never goes past this, in thousandths
 * @param hutRadius        a hideout makes encounters likelier this far round it
 * @param raidRadius       a hideout raids villages this far round it
 * @param raidPermille     the nearest village's nightly chance of a raid, in thousandths
 * @param villageGraceDays villages younger than this are never raided
 */
public record BanditSettings(boolean enabled, int graceDays, long cooldownTicks, int mostPerDay, int basePermille,
                             int maxChancePermille, int hutRadius, int raidRadius, int raidPermille, int villageGraceDays) {

    public static final BanditSettings DEFAULT = new BanditSettings(true, 2, 12_000, 2, 25, 300, 160, 192, 400, 5);

    public BanditSettings {
        if (graceDays < 0 || cooldownTicks < 0 || mostPerDay < 0 || basePermille < 0 || maxChancePermille < 0
                || maxChancePermille > 1000 || basePermille > 1000 || hutRadius < 1 || raidRadius < 1 || raidPermille < 0
                || raidPermille > 1000 || villageGraceDays < 0) {
            throw new IllegalArgumentException("bandit settings out of range: " + graceDays + ", " + cooldownTicks + ", "
                    + mostPerDay + ", " + basePermille + ", " + maxChancePermille + ", " + hutRadius + ", " + raidRadius + ", "
                    + raidPermille + ", " + villageGraceDays);
        }
    }
}
