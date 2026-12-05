package com.devscafe.citymustgrow.common.work;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.persistence.VillageCodecs;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.TreeMap;
import java.util.stream.Stream;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * The wall columns each village's cartographer built ({@code data/citymustgrow_walls.dat} per
 * dimension): when the village grows past its wall, the columns left inside are taken down (and
 * their material goes back to the stock), never a player's own fences.
 */
public final class WallsSavedData extends SavedData {

    /** 1: the built wall columns (the bottom block of each) per village. */
    public static final int FORMAT = 1;

    private record Built(VillageId village, List<Position> columns) {

        static final Codec<Built> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                UUIDUtil.STRING_CODEC.xmap(VillageId::new, VillageId::value).fieldOf("village").forGetter(Built::village),
                VillageCodecs.POSITION.listOf().fieldOf("columns").forGetter(Built::columns)
        ).apply(instance, Built::new));
    }

    public static final Codec<WallsSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("format").forGetter(data -> FORMAT),
            Built.CODEC.listOf().fieldOf("walls").forGetter(data -> data.walls.entrySet().stream()
                    .map(entry -> new Built(entry.getKey(), entry.getValue())).toList())
    ).apply(instance, (format, walls) -> new WallsSavedData(walls)));

    public static final SavedDataType<WallsSavedData> TYPE = new SavedDataType<>(
            CityMustGrowApi.MOD_ID + "_walls", WallsSavedData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final TreeMap<VillageId, List<Position>> walls = new TreeMap<>();

    public WallsSavedData() {
    }

    private WallsSavedData(List<Built> walls) {
        walls.forEach(built -> this.walls.put(built.village(), List.copyOf(built.columns())));
    }

    public List<Position> columns(VillageId village) {
        return walls.getOrDefault(village, List.of());
    }

    public void add(VillageId village, Position column) {
        var columns = columns(village);
        if (!columns.contains(column)) {
            walls.put(village, Stream.concat(columns.stream(), Stream.of(column)).toList());
            setDirty();
        }
    }

    public void remove(VillageId village, Position column) {
        var columns = columns(village);
        if (columns.contains(column)) {
            walls.put(village, columns.stream().filter(other -> !other.equals(column)).toList());
            setDirty();
        }
    }
}
