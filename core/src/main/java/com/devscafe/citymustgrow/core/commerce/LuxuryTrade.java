package com.devscafe.citymustgrow.core.commerce;

import com.devscafe.citymustgrow.core.sim.DayContext;
import com.devscafe.citymustgrow.core.sim.SimulationSystem;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * The goods of no use but their worth, once a day (decision comercios §3). A village makes the
 * goods of its landscape ({@link LuxuryGood#perVillager()} a villager a day, up to
 * {@link LuxuryGood#cap()}), so they are plentiful and cheap at its market; it uses up
 * {@link #USE_BASIS_POINTS} a day of the goods it bought from afar, at least one while any is left,
 * so they stay scarce and dear there and a market that bought too much is never stuck with it.
 * Fractions are carried over whole days with no random draw, as the treasury's dues are.
 */
public final class LuxuryTrade implements SimulationSystem {

    /** Share (basis points) of the goods from afar a village uses up each day. */
    public static final long USE_BASIS_POINTS = 200;

    private final LuxuryGoods goods;
    private final Predicate<Village> on;

    /** @param on whether the system runs for a village (the server's switch, read each day) */
    public LuxuryTrade(LuxuryGoods goods, Predicate<Village> on) {
        this.goods = Objects.requireNonNull(goods, "goods");
        this.on = Objects.requireNonNull(on, "on");
    }

    @Override
    public void simulateDay(Village village, DayContext context) {
        if (!on.test(village)) {
            return;
        }
        var landscape = village.site().landscape();
        var stock = village.stockpile();
        for (var good : goods.goods()) {
            long held = stock.amount(good.item());
            if (good.madeIn(landscape)) {
                long made = Math.min(share(village.population() * good.perVillager(), context.day()), Math.max(0, good.cap() - held));
                if (made > 0) {
                    stock.store(good.item(), made);
                }
            } else if (held > 0) {
                stock.withdrawUpTo(good.item(), Math.max(1, held * USE_BASIS_POINTS / 10_000));
            }
        }
    }

    /** Today's whole share of a daily {@code rate}: what the days so far add up to, minus what yesterday did. */
    static long share(double rate, long day) {
        if (rate <= 0 || day < 0) {
            return 0;
        }
        return (long) Math.floor(rate * (day + 1)) - (long) Math.floor(rate * day);
    }
}
