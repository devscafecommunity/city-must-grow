package com.devscafe.citymustgrow.common.trade;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.persistence.LenientCodecs;
import com.devscafe.citymustgrow.common.persistence.VillageCodecs;
import com.devscafe.citymustgrow.core.trade.Standing;
import com.devscafe.citymustgrow.core.trade.TradeLedger;
import com.devscafe.citymustgrow.core.trade.TradeRecord;
import com.devscafe.citymustgrow.core.trade.TraderId;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * {@link TradeLedger} adapter: players' standing with each village and each village's latest
 * trades, in {@code data/citymustgrow_market.dat} of each dimension. Kept apart from the villages'
 * own file so the market can evolve its format on its own.
 */
public final class MarketSavedData extends SavedData implements TradeLedger {

    /** 1: initial (standings + history). */
    public static final int FORMAT = 1;

    private record StandingEntry(VillageId village, TraderId trader, Standing standing) {
    }

    private record HistoryEntry(VillageId village, List<TradeRecord> trades) {
    }

    private static final Codec<TraderId> TRADER = UUIDUtil.CODEC.xmap(TraderId::new, TraderId::value);

    private static final Codec<TradeRecord.Side> SIDE = Codec.STRING.comapFlatMap(MarketSavedData::side, TradeRecord.Side::name);

    private static final Codec<StandingEntry> STANDING = RecordCodecBuilder.create(instance -> instance.group(
            VillageCodecs.VILLAGE_ID.fieldOf("village").forGetter(StandingEntry::village),
            TRADER.fieldOf("trader").forGetter(StandingEntry::trader),
            Codec.LONG.fieldOf("points").forGetter(entry -> entry.standing().points()),
            Codec.LONG.fieldOf("pending").forGetter(entry -> entry.standing().pending()),
            Codec.LONG.fieldOf("day").forGetter(entry -> entry.standing().day())
    ).apply(instance, (village, trader, points, pending, day) ->
            new StandingEntry(village, trader, new Standing(points, pending, day))));

    private static final Codec<TradeRecord> TRADE = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.fieldOf("time").forGetter(TradeRecord::gameTime),
            TRADER.fieldOf("trader").forGetter(TradeRecord::trader),
            SIDE.fieldOf("side").forGetter(TradeRecord::side),
            VillageCodecs.RESOURCE_ID.fieldOf("item").forGetter(TradeRecord::item),
            Codec.LONG.fieldOf("quantity").forGetter(TradeRecord::quantity),
            Codec.LONG.fieldOf("emeralds").forGetter(TradeRecord::emeralds)
    ).apply(instance, TradeRecord::new));

    private static final Codec<HistoryEntry> HISTORY = RecordCodecBuilder.create(instance -> instance.group(
            VillageCodecs.VILLAGE_ID.fieldOf("village").forGetter(HistoryEntry::village),
            LenientCodecs.skipping(TRADE, "trade").fieldOf("trades").forGetter(HistoryEntry::trades)
    ).apply(instance, HistoryEntry::new));

    public static final Codec<MarketSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("format").forGetter(data -> FORMAT),
            LenientCodecs.skipping(STANDING, "reputation entry").fieldOf("standings").forGetter(MarketSavedData::standingEntries),
            LenientCodecs.skipping(HISTORY, "trade history").fieldOf("history").forGetter(MarketSavedData::historyEntries)
    ).apply(instance, (format, standings, history) -> new MarketSavedData(standings, history)));

    public static final SavedDataType<MarketSavedData> TYPE = new SavedDataType<>(
            CityMustGrowApi.MOD_ID + "_market", MarketSavedData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final TreeMap<VillageId, Map<TraderId, Standing>> standings = new TreeMap<>();
    private final TreeMap<VillageId, ArrayDeque<TradeRecord>> histories = new TreeMap<>();

    public MarketSavedData() {
    }

    private MarketSavedData(List<StandingEntry> standingEntries, List<HistoryEntry> historyEntries) {
        standingEntries.forEach(entry -> put(entry.village(), entry.trader(), entry.standing()));
        historyEntries.forEach(entry -> histories.put(entry.village(), new ArrayDeque<>(entry.trades())));
    }

    @Override
    public Standing standing(VillageId village, TraderId trader) {
        return standings.getOrDefault(village, Map.of()).getOrDefault(trader, Standing.NEW);
    }

    @Override
    public void record(VillageId village, TradeRecord trade, Standing standing) {
        put(village, trade.trader(), standing);
        var history = histories.computeIfAbsent(village, id -> new ArrayDeque<>());
        history.addLast(trade);
        while (history.size() > HISTORY_SIZE) {
            history.removeFirst();
        }
        setDirty();
    }

    @Override
    public List<TradeRecord> history(VillageId village) {
        return List.copyOf(histories.getOrDefault(village, new ArrayDeque<>()));
    }

    /** The trader earned {@code points} of standing with the village outside a trade (defending it, R3.13). */
    public void credit(VillageId village, TraderId trader, long points, long today) {
        put(village, trader, standing(village, trader).earn(points, today));
        setDirty();
    }

    private void put(VillageId village, TraderId trader, Standing standing) {
        standings.computeIfAbsent(village, id -> new HashMap<>()).put(trader, standing);
    }

    /** Sorted by village then trader, so the file is stable across saves. */
    private List<StandingEntry> standingEntries() {
        var entries = new ArrayList<StandingEntry>();
        standings.forEach((village, byTrader) -> byTrader.entrySet().stream()
                .sorted(Map.Entry.comparingByKey((a, b) -> a.value().compareTo(b.value())))
                .forEach(entry -> entries.add(new StandingEntry(village, entry.getKey(), entry.getValue()))));
        return entries;
    }

    private List<HistoryEntry> historyEntries() {
        return histories.entrySet().stream()
                .map(entry -> new HistoryEntry(entry.getKey(), List.copyOf(entry.getValue())))
                .toList();
    }

    private static DataResult<TradeRecord.Side> side(String name) {
        return Arrays.stream(TradeRecord.Side.values()).filter(side -> side.name().equals(name)).findFirst()
                .map(DataResult::success)
                .orElseGet(() -> DataResult.error(() -> "unknown trade side " + name));
    }
}
