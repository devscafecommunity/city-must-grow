package com.devscafe.citymustgrow.core.village;

import java.util.Objects;

/**
 * The village chest in the world: the block players open to see, take from and give to the
 * {@link Stockpile}. It holds nothing itself: the stock is the single source of truth and the chest
 * only opens onto it, by pages, so it is never "full" and losing it loses no goods.
 */
public record Storehouse(Position chest) {

    public Storehouse {
        Objects.requireNonNull(chest, "chest");
    }
}
