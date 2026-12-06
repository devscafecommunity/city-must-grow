package com.devscafe.citymustgrow.common.contract;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.persistence.LenientCodecs;
import com.devscafe.citymustgrow.common.persistence.VillageCodecs;
import com.devscafe.citymustgrow.core.contract.ContractBook;
import com.devscafe.citymustgrow.core.contract.ContractTerms;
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
 * after a restart too (R1.17), with its XP, its lease and whether it is suspended (R1.23, R1.24).
 */
public final class ContractSavedData extends SavedData {

    /** 1: initial. 2: XP, lease and suspension. */
    public static final int FORMAT = 2;

    private record Entry(UUID id, ContractBook.Site site, ContractTerms terms) {
    }

    private static final Codec<Entry> ENTRY = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(Entry::id),
            Codec.STRING.fieldOf("dimension").forGetter(entry -> entry.site().dimension()),
            VillageCodecs.POSITION.fieldOf("pos").forGetter(entry -> entry.site().pos()),
            UUIDUtil.CODEC.fieldOf("owner").forGetter(entry -> entry.site().owner()),
            VillageCodecs.VILLAGE_ID.lenientOptionalFieldOf("village").forGetter(entry -> entry.site().village()),
            Codec.LONG.optionalFieldOf("xp", 0L).forGetter(entry -> entry.terms().xp()),
            Codec.LONG.optionalFieldOf("paid_until_day", 0L).forGetter(entry -> entry.terms().paidUntilDay()),
            Codec.LONG.optionalFieldOf("suspended_since_day", ContractTerms.ACTIVE).forGetter(entry -> entry.terms().suspendedSinceDay())
    ).apply(instance, (id, dimension, pos, owner, village, xp, paidUntil, suspendedSince) ->
            new Entry(id, new ContractBook.Site(dimension, pos, owner, village),
                    new ContractTerms(Math.max(0, xp), paidUntil, Math.max(ContractTerms.ACTIVE, suspendedSince)))));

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
        var terms = new TreeMap<UUID, ContractTerms>();
        entries.forEach(entry -> {
            saved.put(entry.id(), entry.site());
            terms.put(entry.id(), entry.terms());
        });
        book.restore(saved, terms);
    }

    public static ContractSavedData of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    /** Claims {@code id} at {@code site} on game day {@code day} under the given limits; saved when it changed anything. */
    public ContractBook.Claim claim(UUID id, ContractBook.Site site, long day, ContractBook.Limits limits,
                                    java.util.function.Predicate<ContractBook.Site> stillThere) {
        book.limits(limits);
        var before = book.find(id);
        var termsBefore = book.terms(id);
        int known = book.sites().size();
        var result = book.claim(id, site, day, stillThere);
        if (result.accepted() && (!book.find(id).equals(before) || !book.terms(id).equals(termsBefore))
                || book.sites().size() != known) {
            setDirty();
        }
        return result;
    }

    /** The contract's block is gone: it is suspended until its item is placed again (R1.24). */
    public void suspend(UUID id, ContractBook.Site where, long day) {
        book.suspend(id, where, day);
        setDirty();
    }

    /** New XP or a renewed lease. */
    public void update(UUID id, ContractTerms terms) {
        book.update(id, terms);
        setDirty();
    }

    public ContractBook book() {
        return book;
    }

    private List<Entry> entries() {
        var terms = book.terms();
        return book.sites().entrySet().stream()
                .map(entry -> new Entry(entry.getKey(), entry.getValue(), terms.getOrDefault(entry.getKey(), ContractTerms.fresh(0))))
                .toList();
    }
}
