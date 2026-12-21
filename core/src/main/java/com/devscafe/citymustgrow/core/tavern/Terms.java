package com.devscafe.citymustgrow.core.tavern;

import com.devscafe.citymustgrow.core.progression.Effect;
import com.devscafe.citymustgrow.core.progression.PerkTree;
import com.devscafe.citymustgrow.core.progression.Sheet;
import com.devscafe.citymustgrow.core.progression.Skill;

/**
 * What hiring costs one player (decision tavernas-e-mercenarios §6): the base prices and wages of a
 * soldier by tier, and how the player's sheet bends them. Trade haggles the price down (a point per
 * level, and a point for every ten basis points of the price perks); Leadership keeps wages down
 * (a point per level) and leads more men: four, a man more for every two levels and two more for
 * each guard its perks add. Neither discount passes {@link #MAX_DISCOUNT}.
 *
 * @param hireDiscount percent off the price of a hire
 * @param wageDiscount percent off each day's wage
 * @param cap          how many people the player's retinue may hold
 */
public record Terms(int hireDiscount, int wageDiscount, int cap) {

    /** The most either discount reaches, in percent. */
    public static final int MAX_DISCOUNT = 30;
    /** A retinue's size with no Leadership at all. */
    public static final int BASE_CAP = 4;
    /** What a soldier of each tier (1..6) costs to hire, in emeralds. */
    private static final int[] PRICE = {0, 3, 6, 12, 20, 32, 50};
    /** What a soldier of each tier is paid each day, in emeralds. */
    private static final int[] WAGE = {0, 1, 1, 2, 2, 3, 4};
    private static final int PERCENT = 100;
    private static final int BASIS_POINTS_PER_POINT = 10;
    private static final int LEVELS_PER_MAN = 2;
    private static final int MEN_PER_GUARD = 2;

    /** Terms with no sheet behind them: full prices, four men. */
    public static final Terms PLAIN = new Terms(0, 0, BASE_CAP);

    public Terms {
        if (hireDiscount < 0 || hireDiscount > MAX_DISCOUNT || wageDiscount < 0 || wageDiscount > MAX_DISCOUNT || cap < 0) {
            throw new IllegalArgumentException("not terms: " + hireDiscount + "% " + wageDiscount + "% cap " + cap);
        }
    }

    /** The terms a player of this sheet gets. */
    public static Terms of(Sheet sheet, PerkTree tree) {
        int haggled = sheet.level(Skill.TRADE) + sheet.modifier(tree, Effect.PRICE) / BASIS_POINTS_PER_POINT;
        int led = sheet.level(Skill.LEADERSHIP);
        int cap = BASE_CAP + led / LEVELS_PER_MAN + MEN_PER_GUARD * sheet.modifier(tree, Effect.GUARD_CAP);
        return new Terms(Math.min(MAX_DISCOUNT, haggled), Math.min(MAX_DISCOUNT, led), cap);
    }

    /** The base price of one soldier of {@code tier}. */
    public static int basePrice(int tier) {
        return PRICE[Math.clamp(tier, 1, PRICE.length - 1)];
    }

    /** The base daily wage of one soldier of {@code tier}. */
    public static int baseWage(int tier) {
        return WAGE[Math.clamp(tier, 1, WAGE.length - 1)];
    }

    /** {@code amount} with the hire discount off, rounded up; never free if it was not. */
    public int price(int amount) {
        return off(amount, hireDiscount);
    }

    /** {@code amount} of wages with the wage discount off, rounded up; never free if it was not. */
    public int wage(int amount) {
        return off(amount, wageDiscount);
    }

    private static int off(int amount, int percent) {
        if (amount <= 0) {
            return 0;
        }
        return Math.max(1, (amount * (PERCENT - percent) + PERCENT - 1) / PERCENT);
    }
}
