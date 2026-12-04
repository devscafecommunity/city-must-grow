package com.devscafe.citymustgrow.core.trade;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Objects;

/** One trade in a village's history: who sold or bought how much of what, for how many emeralds. */
public record TradeRecord(long gameTime, TraderId trader, Side side, ResourceId item, long quantity, long emeralds) {

    /** Seen from the trader: {@code SOLD} to the village or {@code BOUGHT} from it. */
    public enum Side { SOLD, BOUGHT }

    public TradeRecord {
        Objects.requireNonNull(trader, "trader");
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(item, "item");
    }
}
