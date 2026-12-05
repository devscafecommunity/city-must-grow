package com.devscafe.citymustgrow.common.contract;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.persistence.LenientCodecs;
import com.devscafe.citymustgrow.common.persistence.VillageCodecs;
import com.devscafe.citymustgrow.core.contract.ContractBook;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * The {@link ContractBook} on disk ({@code data/citymustgrow_contracts.dat} of the overworld, one for
 * the whole server): the id of every contract and where it stands, so a copy of one is recognised
 * after a restart too (R1.17).
 */
public final class ContractSavedData extends SavedData {

    /** 1: initial. */
    public static final int FORMAT = 1;

    private record Entry(UUID id, ContractBook.Site site) {
    }

    private static final Codec<Entry> ENTRY = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(Entry::id),
            Codec.STRING.fieldOf("dimension").forGetter(entry -> entry.site().dimension()),
            VillageCodecs.POSITION.fieldOf("pos").forGetter(entry -> entry.site().pos()),
            UUIDUtil.CODEC.fieldOf("owner").forGetter(entry -> entry.site().owner()),
            VillageCodecs.VILLAGE_ID.lenientOptionalFieldOf("village").forGetter(entry -> entry.site().village())
    ).apply(instance, (id, dimension, pos, owner, village) ->
            new Entry(id, new ContractBook.Site(dimension, pos, owner, village))));

    public static final Codec<ContractSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("format").forGetter(data -> FORMAT),
            LenientCodecs.skipping(ENTRY, "contract").fieldOf("contracts").forGetter(ContractSavedData::entries)
    ).apply(instance, (format, entries) -> new ContractSavedData(entries)));

    public static final SavedDataType<ContractSavedData> TYPE = new SavedDataType<>(
            CityMustGrowApi.MOD_ID + "_contracts", ContractSavedData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final ContractBook book = new ContractBook(ContractBook.Limits.DEFAULT);

    public ContractSavedData() {
    }

    private ContractSavedData(List<Entry> entries) {
        var saved = new TreeMap<UUID, ContractBook.Site>();
        entries.forEach(entry -> saved.put(entry.id(), entry.site()));
        book.restore(saved);
    }

    public static ContractSavedData of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    /** Claims {@code id} at {@code site} under the given limits; saved when it changed anything. */
    public ContractBook.Claim claim(UUID id, ContractBook.Site site, ContractBook.Limits limits,
                                    java.util.function.Predicate<ContractBook.Site> stillThere) {
        book.limits(limits);
        var before = book.find(id);
        var result = book.claim(id, site, stillThere);
        if (result.accepted() && !book.find(id).equals(before)) {
            setDirty();
        }
        return result;
    }

    public void release(UUID id, ContractBook.Site where) {
        book.release(id, where);
        setDirty();
    }

    public ContractBook book() {
        return book;
    }

    private List<Entry> entries() {
        return book.sites().entrySet().stream().map(entry -> new Entry(entry.getKey(), entry.getValue())).toList();
    }
}
