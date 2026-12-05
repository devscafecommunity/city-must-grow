package com.devscafe.citymustgrow.core.request;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Optional;
import java.util.function.ToLongFunction;

/**
 * Prices and checks a request: what a villager of a level asks for an item at a grade, and why
 * it can be refused. Pure rules; the server applies them to real inventories.
 *
 * <p>The price is derived from vanilla. The vanilla route to an enchanted tool is a trade that
 * costs its base emeralds plus the enchantment levels, at most 64. A request is quoted against the
 * worst case of its grade (the top of the slice the item is rolled in), times the premium, minus
 * the market value of the materials handed over (which are consumed: a sink, with the fee), plus
 * the surcharge of a rare enchantment. So, by construction, {@code fee + materials} is never
 * below the vanilla route for any item the roll can give.
 */
public final class RequestDesk {

    /** Why a request is refused before anything is taken. */
    public enum Refusal {
        /** This profession does not make that. */
        NOT_OFFERED,
        /** The villager has not the level for it. */
        LEVEL_TOO_LOW,
        /** The grade does not exist. */
        BAD_GRADE,
        /** No such rare enchantment in the table. */
        RARE_UNKNOWN,
        /** The villager has not the level for the rare enchantment. */
        RARE_LEVEL_TOO_LOW
    }

    /** What a request costs and rolls in. */
    public record Quote(RequestOption option, Quality.Range window, Quality.Range slice, long fee, Optional<RareEnchant> rare) {
    }

    /** A quote, or the reason there is none. */
    public record Result(Optional<Quote> quote, Optional<Refusal> refusal) {

        static Result of(Quote quote) {
            return new Result(Optional.of(quote), Optional.empty());
        }

        static Result refused(Refusal refusal) {
            return new Result(Optional.empty(), Optional.of(refusal));
        }
    }

    private RequestDesk() {
    }

    /** What the equivalent vanilla trade costs in emeralds when the item gets {@code levels} enchantment levels. */
    public static long vanillaRoute(RequestOption option, int levels) {
        return Math.min(option.vanillaBase() + (long) levels, 64);
    }

    /**
     * The fee in emeralds for items rolled in {@code slice}, with the materials worth
     * {@code materialsMilli} thousandths of an emerald; never below {@code minFee}.
     */
    public static long fee(RequestRules rules, RequestOption option, Quality.Range slice, long materialsMilli, long rareSurcharge) {
        long worst = vanillaRoute(option, slice.max());
        long asked = Math.ceilDiv(worst * rules.premiumPermille(), (long) RequestRules.WHOLE);
        long base = Math.max(rules.minFee(), asked - Math.max(0, materialsMilli) / 1000);
        return base + rareSurcharge;
    }

    /** Quotes a request, or says why not. {@code materialMilli} is a unit's worth in thousandths of an emerald. */
    public static Result quote(RequestRules rules, ResourceId profession, int villagerLevel, ResourceId item, int grade,
                               Optional<ResourceId> rare, ToLongFunction<ResourceId> materialMilli) {
        var option = rules.option(profession, item);
        if (option.isEmpty()) {
            return Result.refused(Refusal.NOT_OFFERED);
        }
        if (villagerLevel < option.get().minLevel()) {
            return Result.refused(Refusal.LEVEL_TOO_LOW);
        }
        if (grade < 0 || grade >= Quality.GRADES) {
            return Result.refused(Refusal.BAD_GRADE);
        }
        Optional<RareEnchant> chosen = Optional.empty();
        if (rare.isPresent()) {
            chosen = rules.rareEnchant(rare.get());
            if (chosen.isEmpty()) {
                return Result.refused(Refusal.RARE_UNKNOWN);
            }
            if (villagerLevel < chosen.get().minLevel()) {
                return Result.refused(Refusal.RARE_LEVEL_TOO_LOW);
            }
        }
        var window = rules.window(villagerLevel);
        var slice = Quality.slice(window, grade);
        long materials = option.get().materials().entrySet().stream()
                .mapToLong(entry -> entry.getValue() * materialMilli.applyAsLong(entry.getKey())).sum();
        long surcharge = chosen.map(RareEnchant::surcharge).orElse(0L);
        return Result.of(new Quote(option.get(), window, slice, fee(rules, option.get(), slice, materials, surcharge), chosen));
    }
}
