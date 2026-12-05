package com.devscafe.citymustgrow.core.trade;

import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Fake ledger for application-layer tests. */
public final class InMemoryTradeLedger implements TradeLedger {

    private final Map<VillageId, Map<TraderId, Standing>> standings = new LinkedHashMap<>();
    private final Map<VillageId, List<TradeRecord>> histories = new LinkedHashMap<>();

    @Override
    public Standing standing(VillageId village, TraderId trader) {
        return standings.getOrDefault(village, Map.of()).getOrDefault(trader, Standing.NEW);
    }

    @Override
    public void record(VillageId village, TradeRecord trade, Standing standing) {
        standings.computeIfAbsent(village, id -> new LinkedHashMap<>()).put(trade.trader(), standing);
        var history = histories.computeIfAbsent(village, id -> new ArrayList<>());
        history.add(trade);
        while (history.size() > HISTORY_SIZE) {
            history.removeFirst();
        }
    }

    @Override
    public List<TradeRecord> history(VillageId village) {
        return List.copyOf(histories.getOrDefault(village, List.of()));
    }
}
