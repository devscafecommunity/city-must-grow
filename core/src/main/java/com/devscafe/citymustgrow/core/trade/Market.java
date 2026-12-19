package com.devscafe.citymustgrow.core.trade;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Objects;
import java.util.function.LongPredicate;
import java.util.function.LongUnaryOperator;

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
        return scaleDown(curve.valueMicros(stock, stock + quantity), factor);
    }

    /** Emeralds the village charges for {@code quantity} units taken from {@code stock}. */
    public long purchaseCost(PriceCurve curve, long stock, long quantity, int bonusBasisPoints) {
        if (quantity <= 0) {
            return 0;
        }
        long factor = MarketTerms.WHOLE + terms.spreadBasisPoints() - terms.clampBonus(bonusBasisPoints);
        return Math.max(1, scaleUp(curve.valueMicros(stock - quantity, stock), factor));
    }

    /** Stock the village keeps for itself and never sells. */
    public long reserve(PriceCurve curve) {
        return curve.target() * terms.reserveBasisPoints() / MarketTerms.WHOLE;
    }

    /**
     * Emeralds a travelling merchant charges the village for {@code quantity} units brought to
     * {@code stock}: their value on the curve plus {@code markupBasisPoints}, rounded up, at least one.
     * With no markup it is already above {@link #saleValue} (what a player is paid), so a player always
     * sells the village cheaper than the merchant: the merchant is its last resort (village-progression §19).
     */
    public long orderCost(PriceCurve curve, long stock, long quantity, long markupBasisPoints) {
        if (quantity <= 0) {
            return 0;
        }
        return Math.max(1, scaleUp(curve.valueMicros(stock, stock + quantity), MarketTerms.WHOLE + Math.max(0, markupBasisPoints)));
    }

    /**
     * The most of {@code max} units {@code budget} orders from a merchant ({@link #orderCost}), the markup
     * of each quantity told by {@code markupFor}, which must never fall as the quantity grows.
     */
    public long orderable(PriceCurve curve, long stock, long max, long budget, LongUnaryOperator markupFor) {
        return largest(max, quantity -> orderCost(curve, stock, quantity, markupFor.applyAsLong(quantity)) <= budget);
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

    /**
     * The most of {@code max} units, taken out of a stock of {@code stockBefore}, that {@code budget}
     * pays for at the purchase price. Unlike {@link #buyable} no reserve holds: the goods are already
     * out of the chest (R4.10).
     */
    public long affordable(PriceCurve curve, long stockBefore, long max, long budget, int bonusBasisPoints) {
        return largest(Math.min(max, stockBefore), quantity -> purchaseCost(curve, stockBefore, quantity, bonusBasisPoints) <= budget);
    }

    /**
     * {@code floor(micros × factor / SCALE)} without overflow: the whole emeralds and the remainder
     * are scaled apart, which is exact because {@code factor} is below {@code SCALE}.
     */
    private static long scaleDown(long micros, long factor) {
        return Math.floorDiv(micros, SCALE) * factor + Math.floorDiv(Math.floorMod(micros, SCALE) * factor, SCALE);
    }

    /** {@code ceil(micros × factor / SCALE)} without overflow. */
    private static long scaleUp(long micros, long factor) {
        return Math.floorDiv(micros, SCALE) * factor + Math.ceilDiv(Math.floorMod(micros, SCALE) * factor, SCALE);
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
