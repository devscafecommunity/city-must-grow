package com.devscafe.citymustgrow.common.cavalry;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.TreeSet;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * Troop horses sent back to the stables while they stood in a part of the world not loaded
 * (decision arvores-de-tropas §11), {@code data/citymustgrow_steeds.dat} per dimension: their
 * soldier fell or left the office far from them. Each leaves the world when its part of it loads.
 */
public final class SteedsSavedData extends SavedData {

    /** 1: the horses to send back. */
    public static final int FORMAT = 1;

    public static final Codec<SteedsSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.lenientOptionalFieldOf("format", FORMAT).forGetter(data -> FORMAT),
            UUIDUtil.STRING_CODEC.listOf().lenientOptionalFieldOf("released", List.of())
                    .forGetter(data -> List.copyOf(data.released))
    ).apply(instance, (format, released) -> new SteedsSavedData(released)));

    public static final SavedDataType<SteedsSavedData> TYPE = new SavedDataType<>(
            CityMustGrowApi.MOD_ID + "_steeds", SteedsSavedData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final TreeSet<UUID> released = new TreeSet<>();

    public SteedsSavedData() {
    }

    private SteedsSavedData(List<UUID> released) {
        this.released.addAll(released);
    }

    /** {@code horse} goes back to the stables when next seen. */
    public void release(UUID horse) {
        if (released.add(horse)) {
            setDirty();
        }
    }

    /** Whether {@code horse} was sent back, forgetting it: it is being taken away now. */
    public boolean takeBack(UUID horse) {
        boolean was = released.remove(horse);
        if (was) {
            setDirty();
        }
        return was;
    }

    public boolean released(UUID horse) {
        return released.contains(horse);
    }
}
