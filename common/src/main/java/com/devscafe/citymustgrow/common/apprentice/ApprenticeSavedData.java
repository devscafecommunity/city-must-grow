package com.devscafe.citymustgrow.common.apprentice;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.persistence.LenientCodecs;
import com.devscafe.citymustgrow.core.apprentice.Apprenticeship;
import com.devscafe.citymustgrow.core.apprentice.Ledger;
import com.devscafe.citymustgrow.core.apprentice.Rank;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * Every player's standing in the crafts (decision aprendizes), kept with the overworld by UUID. A
 * world saved before apprenticeships has no such file and everyone starts with no craft; a player
 * whose entry cannot be read is skipped and starts again, the others are kept.
 */
public final class ApprenticeSavedData extends SavedData {

    public static final int FORMAT = 1;

    private record Entry(UUID player, Ledger ledger) {
    }

    private static final Codec<Apprenticeship> CURRENT = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("craft").forGetter(Apprenticeship::craft),
            Codec.STRING.optionalFieldOf("master", "").forGetter(Apprenticeship::master),
            Codec.STRING.optionalFieldOf("village", "").forGetter(Apprenticeship::village),
            Codec.INT.optionalFieldOf("chapter", 0).forGetter(Apprenticeship::chapter),
            Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("progress", Map.of()).forGetter(Apprenticeship::progress),
            Codec.LONG.optionalFieldOf("since", 0L).forGetter(Apprenticeship::since),
            Codec.LONG.optionalFieldOf("chapter_since", 0L).forGetter(Apprenticeship::chapterSince),
            Codec.BOOL.optionalFieldOf("without", false).forGetter(Apprenticeship::without),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("choices", Map.of()).forGetter(Apprenticeship::choices),
            Codec.STRING.listOf().optionalFieldOf("remarked", List.of()).forGetter(Apprenticeship::remarked)
    ).apply(instance, Apprenticeship::new));

    private static final Codec<Entry> ENTRY = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("player").forGetter(Entry::player),
            CURRENT.optionalFieldOf("current").forGetter(entry -> entry.ledger().current()),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("ranks", Map.of()).forGetter(entry -> ranks(entry.ledger())),
            Codec.LONG.optionalFieldOf("free_from", 0L).forGetter(entry -> entry.ledger().freeFrom())
    ).apply(instance, (player, current, ranks, free) -> new Entry(player, new Ledger(current, unranks(ranks), free))));

    public static final Codec<ApprenticeSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.optionalFieldOf("format", FORMAT).forGetter(data -> FORMAT),
            LenientCodecs.skipping(ENTRY, "apprentice").optionalFieldOf("players", List.of()).forGetter(ApprenticeSavedData::entries)
    ).apply(instance, (format, players) -> new ApprenticeSavedData(players)));

    public static final SavedDataType<ApprenticeSavedData> TYPE = new SavedDataType<>(
            CityMustGrowApi.MOD_ID + "_apprentices", ApprenticeSavedData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final Map<UUID, Ledger> ledgers = new LinkedHashMap<>();

    public ApprenticeSavedData() {
    }

    private ApprenticeSavedData(List<Entry> players) {
        players.forEach(entry -> ledgers.put(entry.player(), entry.ledger()));
    }

    private static Map<String, String> ranks(Ledger ledger) {
        var saved = new TreeMap<String, String>();
        ledger.ranks().forEach((craft, rank) -> saved.put(craft, rank.key()));
        return saved;
    }

    /** A rank nobody knows any more is no rank. */
    private static Map<String, Rank> unranks(Map<String, String> saved) {
        var ranks = new TreeMap<String, Rank>();
        saved.forEach((craft, key) -> {
            if (Rank.of(key) != Rank.NONE) {
                ranks.put(craft, Rank.of(key));
            }
        });
        return ranks;
    }

    private List<Entry> entries() {
        return ledgers.entrySet().stream().map(entry -> new Entry(entry.getKey(), entry.getValue())).toList();
    }

    /** {@code player}'s ledger; an empty one for someone of no craft. */
    public Ledger ledger(UUID player) {
        return ledgers.getOrDefault(player, Ledger.EMPTY);
    }

    public Optional<Ledger> known(UUID player) {
        return Optional.ofNullable(ledgers.get(player));
    }

    public void put(UUID player, Ledger ledger) {
        if (!ledger.equals(ledgers.put(player, ledger))) {
            setDirty();
        }
    }
}
