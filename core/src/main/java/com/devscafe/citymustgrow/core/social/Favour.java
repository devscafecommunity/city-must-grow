package com.devscafe.citymustgrow.core.social;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Objects;

/**
 * Something one of a village's people asked of a player (decision conversas-e-relacoes): {@code
 * wanted} of {@code item} for the village, of which {@code brought} came already. The village does
 * not wait for it.
 */
public record Favour(ResourceId item, int wanted, int brought, long asked) {

    /** Asked favours left undone this long (days) are given up. */
    public static final long LASTS_DAYS = 3;

    public Favour {
        Objects.requireNonNull(item, "item");
        if (wanted <= 0) {
            throw new IllegalArgumentException("a favour asks for something: " + wanted);
        }
        brought = Math.clamp(brought, 0, wanted);
    }

    public int remaining() {
        return wanted - brought;
    }

    public boolean done() {
        return brought >= wanted;
    }

    /** With {@code count} more brought; never past what was asked. */
    public Favour bringing(int count) {
        return new Favour(item, wanted, brought + count, asked);
    }

    /** Given up by {@code day}. */
    public boolean stale(long day) {
        return day - asked > LASTS_DAYS;
    }
}
