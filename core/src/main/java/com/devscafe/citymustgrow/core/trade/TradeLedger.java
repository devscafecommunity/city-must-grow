package com.devscafe.citymustgrow.core.trade;

import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.List;

/** Port: traders' standing with each village and each village's recent trades. */
public interface TradeLedger {

    /** How many trades each village remembers. */
    int HISTORY_SIZE = 16;

    /** {@link Standing#NEW} for a trader the village has never dealt with. */
    Standing standing(VillageId village, TraderId trader);

    /** Remembers a trade and the trader's standing after it. */
    void record(VillageId village, TradeRecord trade, Standing standing);

    /** The latest {@link #HISTORY_SIZE} trades, oldest first. */
    List<TradeRecord> history(VillageId village);
}
