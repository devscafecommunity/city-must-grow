package com.devscafe.citymustgrow.core.trade;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Objects;

/** One trade in a village's history: who sold or bought how much of what, for how many emeralds. */
public record TradeRecord(long gameTime, TraderId trader, Side side, ResourceId item, long quantity, long emeralds) {

    /**
     * Seen from the trader: {@code SOLD} to the village, {@code BOUGHT} from it, or {@code STOLE}
     * from its warehouse chest ({@code emeralds}: what the goods were worth).
     */
    public enum Side { SOLD, BOUGHT, STOLE }

    public TradeRecord {
        Objects.requireNonNull(trader, "trader");
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(item, "item");
    }
}
