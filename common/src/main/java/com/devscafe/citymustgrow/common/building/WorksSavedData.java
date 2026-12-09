package com.devscafe.citymustgrow.common.building;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.persistence.LenientCodecs;
import com.devscafe.citymustgrow.common.persistence.VillageCodecs;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * What each village built and how ({@code data/citymustgrow_works.dat} per dimension): the
 * blueprint and turn of every work it finished, so what an attack takes can be put back from the
 * same template (R3.12). Houses the world generated have no record and are not repaired.
 */
public final class WorksSavedData extends SavedData {

    /** 1: the works each village finished. */
    public static final int FORMAT = 1;

    /** A finished work: the building on {@code lot}, built from {@code blueprint} turned {@code rotation} times. */
    public record Work(VillageId village, Lot lot, ResourceId blueprint, int rotation) {

        static final Codec<Work> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                VillageCodecs.VILLAGE_ID.fieldOf("village").forGetter(Work::village),
                VillageCodecs.LOT.fieldOf("lot").forGetter(Work::lot),
                VillageCodecs.RESOURCE_ID.fieldOf("blueprint").forGetter(Work::blueprint),
                Codec.intRange(0, 3).fieldOf("rotation").forGetter(Work::rotation)
        ).apply(instance, Work::new));
    }

    public static final Codec<WorksSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("format").forGetter(data -> FORMAT),
            LenientCodecs.skipping(Work.CODEC, "village work").fieldOf("works").forGetter(WorksSavedData::all)
    ).apply(instance, (format, works) -> new WorksSavedData(works)));

    public static final SavedDataType<WorksSavedData> TYPE = new SavedDataType<>(
            CityMustGrowApi.MOD_ID + "_works", WorksSavedData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final TreeMap<VillageId, List<Work>> works = new TreeMap<>();

    public WorksSavedData() {
    }

    private WorksSavedData(List<Work> saved) {
        saved.forEach(work -> works.computeIfAbsent(work.village(), id -> new ArrayList<>()).add(work));
    }

    /** The village finished a work: a newer one on the same lot replaces the older. */
    public void finished(VillageId village, Lot lot, ResourceId blueprint, int rotation) {
        var list = works.computeIfAbsent(village, id -> new ArrayList<>());
        list.removeIf(work -> work.lot().equals(lot));
        list.add(new Work(village, lot, blueprint, rotation));
        setDirty();
    }

    /** The building on {@code lot} is no more (it is being improved into another): its work is forgotten. */
    public void forget(VillageId village, Lot lot) {
        var list = works.get(village);
        if (list != null && list.removeIf(work -> work.lot().equals(lot))) {
            setDirty();
        }
    }

    public List<Work> of(VillageId village) {
        return List.copyOf(works.getOrDefault(village, List.of()));
    }

    private List<Work> all() {
        return works.values().stream().flatMap(List::stream).toList();
    }
}
