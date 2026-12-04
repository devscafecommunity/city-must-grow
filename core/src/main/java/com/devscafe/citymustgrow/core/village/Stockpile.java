package com.devscafe.citymustgrow.core.village;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Collections;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Village storage: resource id to quantity. Quantities are never negative, and iteration
 * order is always sorted by id so the simulation stays deterministic.
 */
public final class Stockpile {

    private final TreeMap<ResourceId, Long> amounts = new TreeMap<>();

    public long amount(ResourceId resource) {
        return amounts.getOrDefault(resource, 0L);
    }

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
