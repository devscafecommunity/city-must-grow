package com.devscafe.citymustgrow.common.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.port.VillageRepositoryContract;
import com.devscafe.citymustgrow.core.village.Construction;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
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
        village.updateHomes(9);
        village.workforce().assign(Map.of(ResourceId.parse("farmer"), 4, ResourceId.parse("mason"), 3));
        village.stockpile().deposit(ResourceId.parse("bread"), 64);
        village.stockpile().deposit(ResourceId.parse("citymustgrow:coin"), 3);
        village.policies().setJobModifier(ResourceId.parse("farmer"), 2.5, 7);
        village.policies().recordFired(ResourceId.parse("citymustgrow:famine"), 3);
        village.workLedger().recordDelivery(ResourceId.parse("citymustgrow:woodcutter"), 11);
        village.stockpile().deposit(ResourceId.parse("bread"), 4);
        var lot = new Lot(ResourceId.parse("citymustgrow:house"), new Position(8, 64, -3), 5, 7);
        village.plan().add(lot);
        var construction = new Construction(lot, ResourceId.parse("village/plains/houses/plains_small_house_1"), 3);
        construction.advance();
        village.startConstruction(construction);
        // A second work beside it (a builder's table's): saved and read back in the same order.
        var shed = new Lot(ResourceId.parse("citymustgrow:storehouse"), new Position(-20, 64, 9), 9, 11);
        village.plan().add(shed);
        var beside = new Construction(shed, ResourceId.parse("citymustgrow:generated/storehouse/v1/9x11/1f0b/oak/0000000000000001"), 1);
        beside.advance();
        beside.advance();
        village.startConstruction(beside);
        village.establishStorehouse(new Position(3, 70, -2));
        village.random().nextLong();
        village.markSimulatedUntil(72_000);
        village.raiseLevel(4);
        data.save(village);
        data.save(Village.found(new VillageId(new UUID(0, 2)),
                VillageSite.at(new Position(-120, 71, 3_400), Landscape.MOUNTAIN), "Pedra Alta", 42L, 0L));

        var reloaded = roundTrip(data);

        assertThat(reloaded.all()).extracting(Village::snapshot)
                .containsExactlyElementsOf(data.all().stream().map(Village::snapshot).toList());
        assertThat(reloaded.find(village.id()).orElseThrow().constructions()).extracting(Construction::lot)
                .containsExactly(lot, shed);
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

    @Test
    void a_village_saved_before_villages_had_a_level_is_a_hamlet() {
        var town = village(6, "Subida");
        town.raiseLevel(3);
        var saved = (CompoundTag) VillageCodecs.SNAPSHOT.encodeStart(NbtOps.INSTANCE, town.snapshot()).getOrThrow();

        assertThat(saved.getIntOr("level", -1)).isEqualTo(3);
        assertThat(VillageCodecs.SNAPSHOT.parse(NbtOps.INSTANCE, saved).getOrThrow().level()).isEqualTo(3);

        saved.remove("level");

        assertThat(VillageCodecs.SNAPSHOT.parse(NbtOps.INSTANCE, saved).getOrThrow().level()).isEqualTo(1);
    }

    @Test
    void format_1_files_load_with_a_legacy_site() {
        var legacy = (CompoundTag) VillageCodecs.SNAPSHOT
                .encodeStart(NbtOps.INSTANCE, village(5, "Antiga").snapshot()).getOrThrow();
        legacy.remove("site");
        var file = new CompoundTag();
        file.putInt("format", 1);
        var list = new ListTag();
        list.add(legacy);
        file.put("villages", list);

        var loaded = VillagesSavedData.CODEC.parse(NbtOps.INSTANCE, file).getOrThrow();

        assertThat(loaded.all()).singleElement()
                .satisfies(v -> assertThat(v.site()).isEqualTo(VillageCodecs.LEGACY_SITE));
    }

    @Test
    void a_village_that_cannot_be_read_is_isolated_and_written_back_untouched() {
        var data = new VillagesSavedData();
        data.save(village(1, "Boa"));
        data.save(village(2, "Estragada"));
        var tag = (CompoundTag) VillagesSavedData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        var list = tag.getListOrEmpty("villages");
        var broken = list.getCompoundOrEmpty(1).copy();
        broken.putString("id", "not a uuid");
        list.set(1, broken);

        var loaded = VillagesSavedData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();

        assertThat(loaded.all()).extracting(Village::name).containsExactly("Boa");
        assertThat(loaded.isolatedCount()).isEqualTo(1);
        var again = (CompoundTag) VillagesSavedData.CODEC.encodeStart(NbtOps.INSTANCE, loaded).getOrThrow();
        assertThat(again.getListOrEmpty("villages")).hasSize(2).contains(broken);
    }

    @Test
    void a_missing_or_invalid_optional_field_takes_its_default() {
        var data = new VillagesSavedData();
        data.save(village(1, "A"));
        var tag = (CompoundTag) VillagesSavedData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        var entry = tag.getListOrEmpty("villages").getCompoundOrEmpty(0);
        entry.putString("lots", "not a list");
        entry.putString("workforce", "nonsense");

        var loaded = VillagesSavedData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();

        assertThat(loaded.all()).hasSize(1);
        assertThat(loaded.isolatedCount()).isZero();
        assertThat(loaded.all().getFirst().plan().lots()).isEmpty();
    }

    private static VillagesSavedData roundTrip(VillagesSavedData data) {
        Tag tag = VillagesSavedData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        return VillagesSavedData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
    }
}
