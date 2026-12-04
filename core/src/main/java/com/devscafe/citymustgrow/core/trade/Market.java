package com.devscafe.citymustgrow.core.trade;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Objects;
import java.util.function.LongPredicate;

/**
 * The pricing engine: turns a {@link PriceCurve} and the {@link MarketTerms} into whole emeralds.
 *
 * <p>Sales are rounded down and purchases up (at least one emerald), both from exact integer
 * values, so rounding can only ever favour the village. Limits (treasury, reserve, the buyer's
 * purse) are found by binary search, as values grow with the quantity.
 */
public final class Market {

    /** What villages pay and get paid in; also their treasury, kept in the stockpile. */
    public static final ResourceId CURRENCY = ResourceId.parse("emerald");

    private static final long SCALE = PriceCurve.MICROS_PER_EMERALD * MarketTerms.WHOLE;

    private final PriceList prices;
    private final MarketTerms terms;

    public Market(PriceList prices, MarketTerms terms) {
        this.prices = Objects.requireNonNull(prices, "prices");
        this.terms = Objects.requireNonNull(terms, "terms");
    }

    public PriceList prices() {
        return prices;
    }

    public MarketTerms terms() {
        return terms;
    }

    /** Emeralds the village pays for {@code quantity} units added to {@code stock}. */
    public long saleValue(PriceCurve curve, long stock, long quantity, int bonusBasisPoints) {
        long factor = MarketTerms.WHOLE - terms.spreadBasisPoints() + terms.clampBonus(bonusBasisPoints);
        return Math.floorDiv(Math.multiplyExact(curve.valueMicros(stock, stock + quantity), factor), SCALE);
    }

    /** Emeralds the village charges for {@code quantity} units taken from {@code stock}. */
    public long purchaseCost(PriceCurve curve, long stock, long quantity, int bonusBasisPoints) {
        if (quantity <= 0) {
            return 0;
        }
        long factor = MarketTerms.WHOLE + terms.spreadBasisPoints() - terms.clampBonus(bonusBasisPoints);
        return Math.max(1, Math.ceilDiv(Math.multiplyExact(curve.valueMicros(stock - quantity, stock), factor), SCALE));
    }

    /** Stock the village keeps for itself and never sells. */
    public long reserve(PriceCurve curve) {
        return curve.target() * terms.reserveBasisPoints() / MarketTerms.WHOLE;
    }

    /** The most units of {@code offered} the village can pay for out of {@code treasury}. */
    public long sellable(PriceCurve curve, long stock, long offered, long treasury, int bonusBasisPoints) {
        return largest(offered, quantity -> saleValue(curve, stock, quantity, bonusBasisPoints) <= treasury);
    }

    /** The most units of {@code wanted} the village can spare and the buyer can pay for. */
    public long buyable(PriceCurve curve, long stock, long wanted, long budget, int bonusBasisPoints) {
        long spare = Math.max(0, stock - reserve(curve));
        return largest(Math.min(wanted, spare), quantity -> purchaseCost(curve, stock, quantity, bonusBasisPoints) <= budget);
    }

    /** Largest {@code q} in {@code [0, max]} that {@code fits}, for predicates that only turn false as q grows. */
    private static long largest(long max, LongPredicate fits) {
        long low = 0;
        long high = Math.max(0, max);
        while (low < high) {
            long mid = low + (high - low + 1) / 2;
            if (fits.test(mid)) {
                low = mid;
            } else {
                high = mid - 1;
            }
        }
        return low;
    }
}
