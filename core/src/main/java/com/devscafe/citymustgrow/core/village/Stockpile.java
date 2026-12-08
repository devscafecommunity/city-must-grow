package com.devscafe.citymustgrow.core.village;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Collections;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.ToLongFunction;

/**
 * Village storage: resource id to quantity. Quantities are never negative, and iteration
 * order is always sorted by id so the simulation stays deterministic.
 *
 * <p>The stock has room for so much of each good ({@link #capacity}, {@link Storage}): what the
 * village is brought or makes is {@link #store stored} as far as there is room and the rest is
 * turned away. {@link #deposit} always takes everything (what the village is owed: founding goods,
 * refunds, payments), so nothing it already had is ever lost to the limit.
 */
public final class Stockpile {

    /** The capacity of a stock nobody limited. */
    public static final long UNLIMITED = Long.MAX_VALUE;

    private final TreeMap<ResourceId, Long> amounts = new TreeMap<>();
    private ToLongFunction<ResourceId> capacity = good -> UNLIMITED;

    /** From now on the stock has room for {@code capacity} of each good (asked every time, so it follows the village). */
    public void limitedBy(ToLongFunction<ResourceId> capacity) {
        this.capacity = Objects.requireNonNull(capacity, "capacity");
    }

    /** How much of {@code resource} the stock has room for in all. */
    public long capacity(ResourceId resource) {
        return Math.max(0, capacity.applyAsLong(resource));
    }

    /** How much more of {@code resource} the stock has room for. */
    public long room(ResourceId resource) {
        return Math.max(0, capacity(resource) - amount(resource));
    }

    /** Puts in as much of {@code quantity} as there is room for; returns what went in. */
    public long store(ResourceId resource, long quantity) {
        requireNonNegative(quantity);
        long stored = Math.min(quantity, room(resource));
        deposit(resource, stored);
        return stored;
    }

    public long amount(ResourceId resource) {
        return amounts.getOrDefault(resource, 0L);
    }

    /** Puts in all of {@code quantity}, whatever the room. */
    public void deposit(ResourceId resource, long quantity) {
        requireNonNegative(quantity);
        Objects.requireNonNull(resource);
        if (quantity > 0) {
            amounts.merge(resource, quantity, Long::sum);
        }
    }

    /** Removes as much as available, up to {@code quantity}; returns the amount removed. */
    public long withdrawUpTo(ResourceId resource, long quantity) {
        requireNonNegative(quantity);
        long taken = Math.min(amount(resource), quantity);
        set(resource, amount(resource) - taken);
        return taken;
    }

    /** Removes exactly {@code quantity} if available; otherwise leaves the stock untouched. */
    public boolean tryWithdraw(ResourceId resource, long quantity) {
        requireNonNegative(quantity);
        boolean available = amount(resource) >= quantity;
        if (available) {
            set(resource, amount(resource) - quantity);
        }
        return available;
    }

    /** Read-only, id-sorted view without empty entries. */
    public NavigableMap<ResourceId, Long> snapshot() {
        return Collections.unmodifiableNavigableMap(new TreeMap<>(amounts));
    }

    private void set(ResourceId resource, long quantity) {
        if (quantity == 0) {
            amounts.remove(resource);
            return;
        }
        amounts.put(resource, quantity);
    }

    private static void requireNonNegative(long quantity) {
        if (quantity < 0) {
            throw new IllegalArgumentException("quantity must be >= 0: " + quantity);
        }
    }
}
