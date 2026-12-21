package com.devscafe.citymustgrow.core.commerce;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The horse dealer's rules (decision comercios §2). Each day a dealer has a few horses, drawn from
 * the dealer's seed and the day (the same for everyone who looks, all day long); a buyer's Riding
 * shows them more of them, the better grades, and horses nearer the top of their grade (a keen eye
 * picks the better of several), and talks the price down. The dealer buys a horse back for half its
 * worth: always below what any buyer pays, so a horse is never bought to be sold back.
 */
public final class HorseDealing {

    /** Horses a dealer has on a day for a buyer who knows nothing of riding. */
    public static final int BASE_LOTS = 3;
    /** One horse more for every this many Riding levels, up to {@link #MAX_LOTS}. */
    public static final int RIDING_PER_LOT = 5;
    public static final int MAX_LOTS = 7;
    /** One more look at each number (the best kept) for every this many Riding levels. */
    public static final int RIDING_PER_LOOK = 7;
    /** A percent off the price for each Riding level, up to {@link #MAX_RIDING_DISCOUNT}. */
    public static final int MAX_RIDING_DISCOUNT = 15;
    /** The dealer buys back at this share (basis points) of a horse's worth. */
    public static final long BUY_BACK_BASIS_POINTS = 5_000;
    /** The most the buyer's trade perks change a price, either way. */
    public static final long MAX_PERK_BASIS_POINTS = 1_000;
    /** A horse's worth runs from this share of its grade's base price (its worst) to that plus {@link #QUALITY_SPAN}. */
    static final double WORST_SHARE = 0.75;
    static final double QUALITY_SPAN = 0.5;
    /** Vanilla's horse coats. */
    public static final int COATS = 7;
    /** Blocks a second for one unit of vanilla's movement speed attribute, on a horse. */
    static final double BLOCKS_PER_SECOND_PER_SPEED = 42.16;
    private static final long WHOLE = 10_000;

    private HorseDealing() {
    }

    /** The grades the dealer shows a buyer of this Riding level. */
    public static List<HorseGrade> shown(int riding) {
        return Arrays.stream(HorseGrade.values()).filter(grade -> riding >= grade.ridingNeeded()).toList();
    }

    /** How many horses the dealer has for a buyer of this Riding level. */
    public static int lots(int riding) {
        return Math.min(MAX_LOTS, BASE_LOTS + Math.max(0, riding) / RIDING_PER_LOT);
    }

    /**
     * The horses for sale on {@code day} by the dealer of {@code seed}, as a buyer of Riding level
     * {@code riding} and trade perks worth {@code perkBasisPoints} sees them.
     */
    public static List<HorseLot> today(long seed, long day, int riding, int perkBasisPoints) {
        var grades = shown(riding);
        int looks = 1 + Math.max(0, riding) / RIDING_PER_LOOK;
        var lots = new ArrayList<HorseLot>();
        for (int i = 0; i < lots(riding); i++) {
            var random = SimRandom.seeded(seed).fork(day).fork(i);
            var grade = pick(grades, random);
            var stats = new HorseStats(grade.speed().at(best(random, looks)), grade.jump().at(best(random, looks)),
                    Math.round(grade.health().at(best(random, looks))));
            lots.add(new HorseLot(i, grade, stats, random.nextInt(COATS), price(grade, stats, riding, perkBasisPoints)));
        }
        return List.copyOf(lots);
    }

    /**
     * The grade a horse brought in reads as (a deed's, or one tamed in the wild): the best grade it
     * reaches in speed and in health; a nag below them all.
     */
    public static HorseGrade gradeOf(HorseStats stats) {
        var grades = HorseGrade.values();
        for (int i = grades.length - 1; i > 0; i--) {
            if (stats.speed() >= grades[i].speed().low() && stats.health() >= grades[i].health().low()) {
                return grades[i];
            }
        }
        return HorseGrade.NAG;
    }

    /** Emeralds a horse is worth to the dealer, before anyone haggles. */
    public static double worth(HorseGrade grade, HorseStats stats) {
        return grade.basePrice() * (WORST_SHARE + QUALITY_SPAN * stats.quality(grade));
    }

    /** What the dealer asks of a buyer of this Riding level and these trade perks: at least one emerald. */
    public static long price(HorseGrade grade, HorseStats stats, int riding, int perkBasisPoints) {
        long off = Math.clamp(riding, 0, MAX_RIDING_DISCOUNT) * 100L + perks(perkBasisPoints);
        return Math.max(1, (long) Math.ceil(worth(grade, stats) * (WHOLE - off) / WHOLE));
    }

    /** What the dealer pays for a horse brought back: half its worth, a little more with trade perks. */
    public static long buyBack(HorseGrade grade, HorseStats stats, int perkBasisPoints) {
        return (long) Math.floor(worth(grade, stats) * (BUY_BACK_BASIS_POINTS + perks(perkBasisPoints)) / WHOLE);
    }

    private static long perks(int basisPoints) {
        return Math.clamp(basisPoints, -MAX_PERK_BASIS_POINTS, MAX_PERK_BASIS_POINTS);
    }

    /** The best of {@code looks} draws from 0 to 1. */
    private static double best(SimRandom random, int looks) {
        double best = 0;
        for (int look = 0; look < looks; look++) {
            best = Math.max(best, random.nextDouble());
        }
        return best;
    }

    private static HorseGrade pick(List<HorseGrade> grades, SimRandom random) {
        int total = grades.stream().mapToInt(HorseGrade::weight).sum();
        int roll = random.nextInt(total);
        for (var grade : grades) {
            roll -= grade.weight();
            if (roll < 0) {
                return grade;
            }
        }
        throw new IllegalStateException("weights add up to " + total);
    }
}
