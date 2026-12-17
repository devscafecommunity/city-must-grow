package com.devscafe.citymustgrow.common.work;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.network.LevelRoadWorks;
import com.devscafe.citymustgrow.common.persistence.VillageCodecs;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.List;
import java.util.TreeMap;
import java.util.TreeSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * The blocks of each village's main street ({@code data/citymustgrow_streets.dat} per dimension):
 * its paving and curbs are blocks like any other to look at, so the village remembers which are its
 * street. That is how a street is known for a way: no lot is planned on it, footpaths join it and
 * the wall leaves it open.
 */
public final class StreetsSavedData extends SavedData {

    /** 1: the paved blocks (the block walked on) per village. */
    public static final int FORMAT = 1;

    private record Paved(VillageId village, List<Position> blocks) {

        static final Codec<Paved> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                UUIDUtil.STRING_CODEC.xmap(VillageId::new, VillageId::value).fieldOf("village").forGetter(Paved::village),
                VillageCodecs.POSITION.listOf().fieldOf("blocks").forGetter(Paved::blocks)
        ).apply(instance, Paved::new));
    }

    public static final Codec<StreetsSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("format").forGetter(data -> FORMAT),
            Paved.CODEC.listOf().fieldOf("streets").forGetter(data -> data.streets.entrySet().stream()
                    .map(entry -> new Paved(entry.getKey(), List.copyOf(entry.getValue()))).toList())
    ).apply(instance, (format, streets) -> new StreetsSavedData(streets)));

    public static final SavedDataType<StreetsSavedData> TYPE = new SavedDataType<>(
            CityMustGrowApi.MOD_ID + "_streets", StreetsSavedData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final TreeMap<VillageId, TreeSet<Position>> streets = new TreeMap<>();
    /** Every paved block of every village, for the many who ask whether a column is a street. */
    private final LongSet paved = new LongOpenHashSet();

    public StreetsSavedData() {
    }

    private StreetsSavedData(List<Paved> saved) {
        saved.forEach(street -> street.blocks().forEach(block -> remember(street.village(), block)));
    }

    public static StreetsSavedData of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    /**
     * What a street is paved with (the way and its edges in any palette, and the gravel and cobbles
     * of before): a block of anything else where a street was is a street no more.
     */
    public static boolean isPaving(BlockState state) {
        return LevelRoadWorks.isRoadBlock(state);
    }

    /** Whether the block at {@code pos} was paved as a village's street. */
    public boolean isStreet(BlockPos pos) {
        return paved.contains(pos.asLong());
    }

    /** The blocks of the village's street, paved or found paved. */
    public List<Position> blocks(VillageId village) {
        var blocks = streets.get(village);
        return blocks == null ? List.of() : List.copyOf(blocks);
    }

    /** The village's street runs over {@code block}; true if that is news. */
    public boolean add(VillageId village, Position block) {
        boolean added = remember(village, block);
        if (added) {
            setDirty();
        }
        return added;
    }

    private boolean remember(VillageId village, Position block) {
        paved.add(BlockPos.asLong(block.x(), block.y(), block.z()));
        return streets.computeIfAbsent(village, fresh -> new TreeSet<>()).add(block);
    }
}
