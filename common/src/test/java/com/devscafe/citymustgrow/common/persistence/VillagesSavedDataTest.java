package com.devscafe.citymustgrow.common.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.port.VillageRepositoryContract;
import com.devscafe.citymustgrow.core.village.Village;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

class VillagesSavedDataTest extends VillageRepositoryContract {

    @Override
    protected VillageRepository newRepository() {
        return new VillagesSavedData();
    }

    @Test
    void survives_an_nbt_round_trip_with_identical_state() {
        var data = new VillagesSavedData();
        var village = village(1, "Pedra Alta");
        village.growPopulation(7);
        village.stockpile().deposit(ResourceId.parse("bread"), 64);
        village.stockpile().deposit(ResourceId.parse("citymustgrow:coin"), 3);
        village.random().nextLong();
        village.markSimulatedUntil(72_000);
        data.save(village);
        data.save(village(2, "Vale Verde"));

        var reloaded = roundTrip(data);

        assertThat(reloaded.all()).extracting(Village::snapshot)
                .containsExactlyElementsOf(data.all().stream().map(Village::snapshot).toList());
    }

    @Test
    void reloaded_village_continues_the_same_random_stream() {
        var data = new VillagesSavedData();
        var village = village(1, "A");
        data.save(village);

        var reloaded = roundTrip(data).find(village.id()).orElseThrow();

        assertThat(reloaded.random().nextLong()).isEqualTo(village.random().nextLong());
    }

    @Test
    void saving_or_removing_marks_the_data_dirty() {
        var data = new VillagesSavedData();
        assertThat(data.isDirty()).isFalse();

        data.save(village(1, "A"));
        assertThat(data.isDirty()).isTrue();

        data.setDirty(false);
        data.remove(village(1, "A").id());
        assertThat(data.isDirty()).isTrue();
    }

    @Test
    void stores_the_schema_format_version() {
        Tag tag = VillagesSavedData.CODEC.encodeStart(NbtOps.INSTANCE, new VillagesSavedData()).getOrThrow();

        assertThat(tag.asCompound().orElseThrow().getIntOr("format", -1)).isEqualTo(VillagesSavedData.FORMAT);
    }

    private static VillagesSavedData roundTrip(VillagesSavedData data) {
        Tag tag = VillagesSavedData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        return VillagesSavedData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
    }
}
