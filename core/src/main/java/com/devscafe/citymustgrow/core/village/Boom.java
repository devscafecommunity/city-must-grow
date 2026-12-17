package com.devscafe.citymustgrow.core.village;

/**
 * The founding boom (decision {@code geracao-de-vilas.md} §10): a young village draws settlers
 * from the wilds, more than it has beds for, as a frontier town does. They camp till the village
 * builds them houses, and their hands are what gets the first houses built. Without it a village
 * born with its town hall stays as it was born: every bed taken, so nobody is born, and too few
 * hands to build the house that would make room.
 *
 * <p>Its first days are a truce ({@link #inTruce}): nothing hostile is let linger on its land, and
 * if it loses everyone all the same, settlers still come to it. A village must not be undone by its
 * first night.
 *
 * @param enabled         off: a village grows only by births into free beds
 * @param pioneers        settlers a young village takes beyond its beds
 * @param untilLevel      the boom lasts while the village is below this level
 * @param arrivalPermille chance, per thousand, each place still open fills on a given day
 * @param mostPerDay      settlers who arrive on one day, at most
 * @param truceDays       the days after its founding the village is under truce
 */
public record Boom(boolean enabled, int pioneers, int untilLevel, int arrivalPermille, int mostPerDay, int truceDays) {

    /**
     * Four settlers beyond the beds till the village is a town; each open place fills half the days,
     * two a day at most; five days of truce.
     */
    public static final Boom DEFAULT = new Boom(true, 4, VillageLevel.TOWN, 500, 2, 5);
    /** No boom and no truce: what the mod did before. */
    public static final Boom OFF = new Boom(false, DEFAULT.pioneers, DEFAULT.untilLevel, DEFAULT.arrivalPermille,
            DEFAULT.mostPerDay, DEFAULT.truceDays);

    public Boom {
        if (pioneers < 0 || untilLevel < VillageLevel.HAMLET || arrivalPermille < 0 || arrivalPermille > 1000
                || mostPerDay < 0 || truceDays < 0) {
            throw new IllegalArgumentException("need pioneers >= 0, untilLevel >= 1, 0 <= arrivalPermille <= 1000,"
                    + " mostPerDay >= 0 and truceDays >= 0: " + pioneers + ", " + untilLevel + ", " + arrivalPermille
                    + ", " + mostPerDay + ", " + truceDays);
        }
    }

    /** Whether a village founded on {@code founded} is under its truce on {@code today}: never one founded before days were kept. */
    public boolean inTruce(java.util.OptionalLong founded, long today) {
        return enabled && founded.isPresent() && today >= founded.getAsLong() && today - founded.getAsLong() < truceDays;
    }

    /** Settlers the village could still take today: none once it is grown, or with the boom off. */
    public int openPlaces(int level, int homes, int population) {
        if (!enabled || level >= untilLevel) {
            return 0;
        }
        return Math.max(0, Math.min(mostPerDay, homes + pioneers - population));
    }

    public double arrivalChance() {
        return arrivalPermille / 1000.0;
    }
}
