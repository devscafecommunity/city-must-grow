package com.devscafe.citymustgrow.common.reading;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.persistence.LenientCodecs;
import com.devscafe.citymustgrow.core.reading.ReadingLog;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * Every player's reading (decision livros §5), kept with the overworld by UUID: the book under way
 * as last seen, the books read, the perks books unlocked and the readings begun. A log that cannot be
 * read is dropped (that player's reading starts again) rather than losing the world's others.
 */
public final class ReadingSavedData extends SavedData {

    public static final int FORMAT = 1;

    private record Entry(UUID player, Optional<ReadingLog.Current> current, List<String> finished, List<String> perks, long copies) {

        static Entry of(UUID player, ReadingLog log) {
            return new Entry(player, log.current(), log.finished(), log.perks(), log.copies());
        }

        ReadingLog log() {
            return new ReadingLog(current, finished, perks, copies);
        }
    }

    private static final Codec<ReadingLog.Current> CURRENT = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("book").forGetter(ReadingLog.Current::book),
            Codec.LONG.fieldOf("copy").forGetter(ReadingLog.Current::copy),
            Codec.INT.fieldOf("read").forGetter(ReadingLog.Current::read),
            Codec.INT.fieldOf("total").forGetter(ReadingLog.Current::total)
    ).apply(instance, ReadingLog.Current::new));

    private static final Codec<Entry> ENTRY = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("player").forGetter(Entry::player),
            CURRENT.optionalFieldOf("current").forGetter(Entry::current),
            Codec.STRING.listOf().optionalFieldOf("finished", List.of()).forGetter(Entry::finished),
            Codec.STRING.listOf().optionalFieldOf("perks", List.of()).forGetter(Entry::perks),
            Codec.LONG.optionalFieldOf("copies", 0L).forGetter(Entry::copies)
    ).apply(instance, Entry::new));

    public static final Codec<ReadingSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("format").forGetter(data -> FORMAT),
            LenientCodecs.skipping(ENTRY, "reading").fieldOf("players").forGetter(ReadingSavedData::entries)
    ).apply(instance, (format, players) -> new ReadingSavedData(players)));

    public static final SavedDataType<ReadingSavedData> TYPE = new SavedDataType<>(
            CityMustGrowApi.MOD_ID + "_readings", ReadingSavedData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final Map<UUID, ReadingLog> logs = new LinkedHashMap<>();

    public ReadingSavedData() {
    }

    private ReadingSavedData(List<Entry> players) {
        players.forEach(entry -> logs.put(entry.player(), entry.log()));
    }

    private List<Entry> entries() {
        return logs.entrySet().stream().map(entry -> Entry.of(entry.getKey(), entry.getValue())).toList();
    }

    /** {@code player}'s reading; a new one if they have none yet. */
    public ReadingLog log(UUID player) {
        return logs.getOrDefault(player, ReadingLog.NEW);
    }

    public void put(UUID player, ReadingLog log) {
        if (!log.equals(logs.put(player, log))) {
            setDirty();
        }
    }
}
