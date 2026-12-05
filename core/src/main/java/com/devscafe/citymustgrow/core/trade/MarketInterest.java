package com.devscafe.citymustgrow.core.trade;

/**
 * How much a village cares for a good a player sells it, in three tiers, and the standing a sale
 * earns: always the usual standing, plus a bonus by tier.
 * <ul>
 *   <li>{@link Tier#BUILDING} (yellow): materials of the building the village wants and cannot
 *       afford yet, while it still lacks them: +100% (twice the usual standing).</li>
 *   <li>{@link Tier#FOOD} (green): what it eats, always wanted; the bonus follows how much food it
 *       has: +200% with none left down to +50% with {@link #PLENTY_OF_FOOD_DAYS} days or more.</li>
 *   <li>{@link Tier#RARE} (blue): rare, valuable or useful goods (iron, gold, diamonds...), by the
 *       rarity the price files give them: up to +200% (three times the usual standing).</li>
 * </ul>
 * Anything else earns the usual standing. Building needs come first, then food, then rare goods.
 *
 * @param wanted          units the village still asks for (0: none in particular)
 * @param standingPercent standing earned per sale, in percent of the usual (100 = usual)
 */
public record MarketInterest(Tier tier, long wanted, int standingPercent) {

    public enum Tier { NONE, BUILDING, FOOD, RARE }

    public static final MarketInterest NONE = new MarketInterest(Tier.NONE, 0, 100);
    public static final int USUAL = 100;
    static final int BUILDING_BONUS = 100;
    static final int MAX_FOOD_BONUS = 200;
    static final int MIN_FOOD_BONUS = 50;
    /** With this many days of food in stock, food earns its smallest bonus. */
    public static final double PLENTY_OF_FOOD_DAYS = 6;
    /** A rare good's bonus is its rarity times this, at most {@link #MAX_RARE_BONUS}. */
    static final int MAX_RARE_BONUS = 200;

    /**
     * @param buildingMissing units of the good the wanted building still lacks (0 if none)
     * @param food            whether villagers eat it
     * @param foodMissing     units of it the village wants for its coming days of food
     * @param foodDays        days of food in stock
     * @param rarity          from the price files: 0 not rare, 1 useful (iron), 2 valuable (gold), 3+ rare (diamond)
     */
    public static MarketInterest of(long buildingMissing, boolean food, long foodMissing, double foodDays, double rarity) {
        if (buildingMissing > 0) {
            return new MarketInterest(Tier.BUILDING, buildingMissing, USUAL + BUILDING_BONUS);
        }
        if (food) {
            double plenty = Math.clamp(foodDays / PLENTY_OF_FOOD_DAYS, 0, 1);
            int bonus = (int) Math.round(MAX_FOOD_BONUS - plenty * (MAX_FOOD_BONUS - MIN_FOOD_BONUS));
            return new MarketInterest(Tier.FOOD, Math.max(0, foodMissing), USUAL + bonus);
        }
        if (rarity > 0) {
            int bonus = (int) Math.min(MAX_RARE_BONUS, Math.round(rarity * MAX_RARE_BONUS / 3));
            return new MarketInterest(Tier.RARE, 0, USUAL + bonus);
        }
        return NONE;
    }

    /** Standing a sale of {@code quantity} units worth {@code emeralds} earns: a base, then the tier's multiplier. */
    public long standingFor(long quantity, long emeralds) {
        long usual = baseStanding(quantity) + Math.max(0, emeralds);
        return usual * standingPercent / USUAL;
    }

    /** Every sale earns something, cheap goods too: a point per {@link #UNITS_PER_POINT} units, at least one. */
    static long baseStanding(long quantity) {
        return Math.max(1, (quantity + UNITS_PER_POINT - 1) / UNITS_PER_POINT);
    }

    static final long UNITS_PER_POINT = 16;
}
