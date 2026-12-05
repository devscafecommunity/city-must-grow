package com.devscafe.citymustgrow.core.trade;

import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Click-rate limit on market orders: a trader may place at most {@code maxOrders} orders within any
 * window of {@code windowTicks} game ticks. Stops a client from flooding the server with orders;
 * refused orders still count, so hammering never gets through sooner.
 */
public final class OrderLimiter {

    /** Ten orders a second is far beyond a human, and cheap for the server. */
    public static final OrderLimiter.Rate DEFAULT = new Rate(10, 20);

    /** At most {@code maxOrders} orders per {@code windowTicks} ticks. */
    public record Rate(int maxOrders, long windowTicks) {
        public Rate {
            if (maxOrders < 1 || windowTicks < 1) {
                throw new IllegalArgumentException("rate must allow at least one order per tick window");
            }
        }
    }

    private final Rate rate;
    private final Map<TraderId, ArrayDeque<Long>> recent = new LinkedHashMap<>();

    public OrderLimiter(Rate rate) {
        this.rate = Objects.requireNonNull(rate, "rate");
    }

    /** Whether the trader's order at {@code gameTime} may go ahead; records the attempt either way. */
    public boolean allow(TraderId trader, long gameTime) {
        var times = recent.computeIfAbsent(trader, id -> new ArrayDeque<>());
        while (!times.isEmpty() && times.peekFirst() <= gameTime - rate.windowTicks()) {
            times.removeFirst();
        }
        boolean allowed = times.size() < rate.maxOrders();
        if (allowed) {
            times.addLast(gameTime);
        }
        return allowed;
    }

    /** Forgets a trader (they left). */
    public void forget(TraderId trader) {
        recent.remove(trader);
    }
}
