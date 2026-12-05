package com.devscafe.citymustgrow.core.network;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.List;
import java.util.Objects;

/**
 * Caravan windfalls (R1.27-R1.29): now and then a trip brings a lot of something rare, picked from
 * a table. Rare but regular: no windfall for a route during {@code cooldownDays}, then a chance that
 * climbs until it is certain at {@code guaranteeDays}. The road, the affinity and the distance of the
 * route raise the chance a little. Budgets keep big networks from flooding with rare goods: a
 * number of windfalls per week for the network (growing with the square root of its villages) and per
 * village, and a ceiling on how much of a good a village holds.
 *
 * @param entries            what can be won
 * @param baseChancePermille chance (1/1000) per trip, after the cooldown, before the route's bonuses
 * @param cooldownDays       days after a windfall (or the route's first trip) with no chance at all
 * @param guaranteeDays      days after which the next trip surely brings one
 * @param roadBonusPercent   percent added to the chance by a built road between the two villages
 * @param affinityBonusPercent percent added per 10 points of affinity
 * @param distanceBonusPercentPer100 percent added per 100 blocks of distance
 * @param networkPerWeek     windfalls a lone village's network may see per week; grows with sqrt(villages)
 * @param villagePerWeek     windfalls one village may receive per week
 * @param stockCap           units of a good above which a village takes no more of it from a windfall
 */
public record Windfalls(List<Entry> entries, int baseChancePermille, int cooldownDays, int guaranteeDays,
                        int roadBonusPercent, int affinityBonusPercent, int distanceBonusPercentPer100,
                        int networkPerWeek, int villagePerWeek, long stockCap) {

    /** A lot of {@code min..max} units of {@code good}, drawn {@code weight} parts in the table's total. */
    public record Entry(ResourceId good, int weight, int min, int max) {

        public Entry {
            Objects.requireNonNull(good, "good");
            if (weight < 1 || min < 1 || max < min) {
                throw new IllegalArgumentException("a windfall entry has weight >= 1 and 1 <= min <= max: " + good);
            }
        }
    }

    public static final Windfalls NONE = new Windfalls(List.of(), 150, 3, 30, 25, 10, 10, 2, 1, 256);

    public Windfalls {
        entries = List.copyOf(entries);
        if (baseChancePermille < 0 || baseChancePermille > 1000 || cooldownDays < 0 || guaranteeDays <= cooldownDays
                || roadBonusPercent < 0 || affinityBonusPercent < 0 || distanceBonusPercentPer100 < 0
                || networkPerWeek < 0 || villagePerWeek < 0 || stockCap < 0) {
            throw new IllegalArgumentException("bad windfall settings");
        }
    }

    public int totalWeight() {
        return entries.stream().mapToInt(Entry::weight).sum();
    }

    /** Windfalls the whole network may see in a week, for a network of {@code villages}. */
    public int networkBudget(int villages) {
        return (int) Math.ceil(networkPerWeek * Math.sqrt(Math.max(0, villages)));
    }

    /**
     * Chance (0..1) that a trip brings a windfall {@code daysSince} days after the route's last one,
     * for a route with the given bonuses (percent).
     */
    public double chance(long daysSince, int bonusPercent) {
        if (daysSince < cooldownDays) {
            return 0;
        }
        double base = Math.min(1.0, baseChancePermille / 1000.0 * (1 + bonusPercent / 100.0));
        double climb = Math.min(1.0, (double) (daysSince - cooldownDays) / (guaranteeDays - cooldownDays));
        return base + (1 - base) * climb;
    }
}
