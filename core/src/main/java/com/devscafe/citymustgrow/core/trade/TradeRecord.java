package com.devscafe.citymustgrow.core.trade;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Objects;

/** One trade in a village's history: who sold or bought how much of what, for how many emeralds. */
public record TradeRecord(long gameTime, TraderId trader, Side side, ResourceId item, long quantity, long emeralds) {

    /**
     * Seen from the trader: {@code SOLD} to the village, {@code BOUGHT} from it, {@code STOLE}
     * from its warehouse chest ({@code emeralds}: what the goods were worth), or {@code HARMED} one
     * of its villagers or golems ({@code item}: the creature, {@code quantity}: 1 a blow, 0 a
     * killing, {@code emeralds}: the standing it cost, R4.9).
     */
    public enum Side { SOLD, BOUGHT, STOLE, HARMED }

    public TradeRecord {
        Objects.requireNonNull(trader, "trader");
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(item, "item");
    }
}
