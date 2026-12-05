package com.devscafe.citymustgrow.common.request;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.persistence.LenientCodecs;
import com.devscafe.citymustgrow.common.persistence.VillageCodecs;
import com.devscafe.citymustgrow.core.request.Request;
import com.devscafe.citymustgrow.core.request.RequestBook;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * The villagers' queues, in {@code data/citymustgrow_requests.dat} of each dimension: what players
 * paid for and have not collected yet, and the weekly counts behind the caps. A request is stored
 * as how to make it (item, levels, seed), never as an item, so the file needs no registry data.
 * Every field but the format is optional, so older saves load.
 */
public final class RequestSavedData extends SavedData {

    /** 1: initial. */
    public static final int FORMAT = 1;

    private record Count(UUID id, int count) {
    }

    private static final Codec<Request> REQUEST = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.fieldOf("id").forGetter(Request::id),
            UUIDUtil.CODEC.fieldOf("villager").forGetter(Request::villager),
            UUIDUtil.CODEC.fieldOf("player").forGetter(Request::player),
            VillageCodecs.RESOURCE_ID.fieldOf("item").forGetter(Request::item),
            Codec.INT.fieldOf("grade").forGetter(Request::grade),
            Codec.INT.fieldOf("levels").forGetter(Request::levels),
            Codec.LONG.fieldOf("seed").forGetter(Request::seed),
            VillageCodecs.RESOURCE_ID.optionalFieldOf("rare").forGetter(Request::rare),
            Codec.INT.optionalFieldOf("rare_level", 0).forGetter(Request::rareLevel),
            Codec.LONG.fieldOf("placed_at").forGetter(Request::placedAt),
            Codec.LONG.fieldOf("ready_at").forGetter(Request::readyAt)
    ).apply(instance, Request::new));

    private static final Codec<Count> COUNT = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(Count::id),
            Codec.INT.fieldOf("count").forGetter(Count::count)
    ).apply(instance, Count::new));

    public static final Codec<RequestSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.optionalFieldOf("format", FORMAT).forGetter(data -> FORMAT),
            LenientCodecs.skipping(REQUEST, "request").optionalFieldOf("requests", List.of())
                    .forGetter(data -> data.book.all()),
            Codec.LONG.optionalFieldOf("next_id", 1L).forGetter(data -> data.book.nextId()),
            Codec.LONG.optionalFieldOf("week", -1L).forGetter(data -> data.book.week()),
            LenientCodecs.skipping(COUNT, "villager count").optionalFieldOf("villager_week", List.of())
                    .forGetter(data -> counts(data.book.villagerWeeks())),
            LenientCodecs.skipping(COUNT, "player count").optionalFieldOf("player_week", List.of())
                    .forGetter(data -> counts(data.book.playerWeeks()))
    ).apply(instance, (format, requests, nextId, week, villagers, players) ->
            new RequestSavedData(new RequestBook(requests, nextId, week, map(villagers), map(players)))));

    public static final SavedDataType<RequestSavedData> TYPE = new SavedDataType<>(
            CityMustGrowApi.MOD_ID + "_requests", RequestSavedData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final RequestBook book;

    public RequestSavedData() {
        this(new RequestBook());
    }

    private RequestSavedData(RequestBook book) {
        this.book = book;
    }

    /** The live book; callers that change it call {@link #setDirty()}. */
    public RequestBook book() {
        return book;
    }

    private static List<Count> counts(Map<UUID, Integer> counts) {
        return new TreeMap<>(counts).entrySet().stream().map(entry -> new Count(entry.getKey(), entry.getValue())).toList();
    }

    private static Map<UUID, Integer> map(List<Count> counts) {
        var map = new TreeMap<UUID, Integer>();
        counts.forEach(count -> map.put(count.id(), count.count()));
        return map;
    }
}
