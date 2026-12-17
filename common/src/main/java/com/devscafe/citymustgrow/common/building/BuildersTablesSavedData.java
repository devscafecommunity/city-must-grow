package com.devscafe.citymustgrow.common.building;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.persistence.LenientCodecs;
import com.devscafe.citymustgrow.common.persistence.VillageCodecs;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * Who builds at each builder's table ({@code data/citymustgrow_builders_tables.dat} per dimension;
 * decision {@code oficinas-vivas} §3): the inhabitant a player named at the table is the builder of
 * the work the table adds to the village's. A table nobody was named at, the village fills itself.
 */
public final class BuildersTablesSavedData extends SavedData {

    /** 1: the builder named at each table. */
    public static final int FORMAT = 1;

    /** The builder {@code person} of {@code village}, named at the table at {@code table}. */
    public record Choice(long table, VillageId village, InhabitantId person) {

        static final Codec<Choice> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.LONG.fieldOf("table").forGetter(Choice::table),
                VillageCodecs.VILLAGE_ID.fieldOf("village").forGetter(Choice::village),
                UUIDUtil.CODEC.xmap(InhabitantId::new, InhabitantId::value).fieldOf("person").forGetter(Choice::person)
        ).apply(instance, Choice::new));
    }

    public static final Codec<BuildersTablesSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("format").forGetter(data -> FORMAT),
            LenientCodecs.skipping(Choice.CODEC, "builder's table").fieldOf("choices").forGetter(BuildersTablesSavedData::all)
    ).apply(instance, (format, choices) -> new BuildersTablesSavedData(choices)));

    public static final SavedDataType<BuildersTablesSavedData> TYPE = new SavedDataType<>(
            CityMustGrowApi.MOD_ID + "_builders_tables", BuildersTablesSavedData::new, CODEC,
            DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final TreeMap<Long, Choice> choices = new TreeMap<>();

    public BuildersTablesSavedData() {
    }

    private BuildersTablesSavedData(List<Choice> saved) {
        saved.forEach(choice -> choices.put(choice.table(), choice));
    }

    /** Names {@code person} the builder of the table at {@code table}; none (empty) leaves it to the village. */
    public void name(BlockPos table, VillageId village, Optional<InhabitantId> person) {
        if (person.isPresent()) {
            choices.put(table.asLong(), new Choice(table.asLong(), village, person.get()));
        } else {
            choices.remove(table.asLong());
        }
        setDirty();
    }

    /** Who was named at the table, if anyone. */
    public Optional<InhabitantId> at(BlockPos table) {
        return Optional.ofNullable(choices.get(table.asLong())).map(Choice::person);
    }

    /** The builders named at the village's tables, in the order of the tables' places. */
    public List<InhabitantId> of(VillageId village) {
        return choices.values().stream().filter(choice -> choice.village().equals(village)).map(Choice::person).distinct()
                .toList();
    }

    /** The village is gone: its tables name nobody. */
    public void forget(VillageId village) {
        if (choices.values().removeIf(choice -> choice.village().equals(village))) {
            setDirty();
        }
    }

    private List<Choice> all() {
        return List.copyOf(choices.values());
    }
}
