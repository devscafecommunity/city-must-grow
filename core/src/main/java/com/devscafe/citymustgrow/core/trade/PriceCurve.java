package com.devscafe.citymustgrow.core.trade;

/**
 * Unit price of one good as a function of the village's stock: {@code p(s) = 2·base·T / (T + s)}.
 * Scarce goods cost up to twice the base price, the base price holds at the target stock
 * {@code T}, and surpluses push the price towards zero.
 *
 * <p>A lot is worth the integral of {@code p} over the stock it moves. Values are computed from
 * one cumulative function rounded to micro-emeralds, so they add up exactly however a range of
 * stock is split: selling in many small lots can never be worth more than selling at once.
 * {@link StrictMath} keeps every platform on the same numbers.
 */
public record PriceCurve(double basePrice, long target) {

    public static final long MICROS_PER_EMERALD = 1_000_000L;
    /** Bounds that keep every value inside a {@code long}: at most 1000 emeralds a unit, 10 million units wanted. */
    public static final double MAX_BASE_PRICE = 1_000;
    public static final long MAX_TARGET = 10_000_000L;

    public PriceCurve {
        requireBasePrice(basePrice);
        if (target < 1 || target > MAX_TARGET) {
            throw new IllegalArgumentException("target stock must be within 1.." + MAX_TARGET + ": " + target);
        }
    }

    static double requireBasePrice(double basePrice) {
        if (!(basePrice > 0) || basePrice > MAX_BASE_PRICE) {
            throw new IllegalArgumentException("base price must be within 0.." + MAX_BASE_PRICE + ": " + basePrice);
        }
        return basePrice;
    }

    /** Emeralds per unit at this stock level (for display; trades use {@link #valueMicros}). */
    public double unitPrice(long stock) {
        return 2 * basePrice * target / (double) (target + stock);
    }

    /** Value of the first {@code stock} units, in micro-emeralds. */
    public long cumulativeMicros(long stock) {
        if (stock < 0) {
            throw new IllegalArgumentException("stock must be >= 0: " + stock);
        }
        return Math.round(MICROS_PER_EMERALD * 2 * basePrice * target * StrictMath.log1p((double) stock / target));
    }

    /** Value, in micro-emeralds, of the units between two stock levels (in either order). */
    public long valueMicros(long fromStock, long toStock) {
        return cumulativeMicros(Math.max(fromStock, toStock)) - cumulativeMicros(Math.min(fromStock, toStock));
    }
}
