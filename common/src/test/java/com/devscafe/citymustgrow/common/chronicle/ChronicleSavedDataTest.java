package com.devscafe.citymustgrow.common.chronicle;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.chronicle.DayLedger;
import com.devscafe.citymustgrow.core.chronicle.DayLedgers;
import com.devscafe.citymustgrow.core.chronicle.Fallen;
import com.devscafe.citymustgrow.core.chronicle.Sky;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

class ChronicleSavedDataTest {

    private static final VillageId VILLAGE = new VillageId(new UUID(5, 1));
    private static final VillageId OTHER = new VillageId(new UUID(5, 2));

    @Test
    void a_villages_days_are_kept_across_a_save() {
        var data = new ChronicleSavedData();
        data.note(VILLAGE, 22, day -> day.under(Sky.THUNDER).sighted("minecraft:zombie", 9, true)
                .sighted("minecraft:skeleton", 3, true).repelled(4)
                .fell(new Fallen("Rui Lobo", true, "minecraft:zombie")).fell(new Fallen("Tomé Sá", false, Fallen.FIRE))
                .faring("declining", 12));
        data.note(VILLAGE, 23, day -> day.under(Sky.CLEAR));

        var reloaded = roundTrip(data);

        assertThat(reloaded.days(VILLAGE)).isEqualTo(data.days(VILLAGE)).hasSize(2);
        var day = reloaded.days(VILLAGE).getFirst();
        assertThat(day.sky()).isEqualTo(Sky.THUNDER);
        assertThat(day.foesInOrder()).containsExactly(java.util.Map.entry("minecraft:skeleton", 3L),
                java.util.Map.entry("minecraft:zombie", 9L));
        assertThat(day.fallen()).extracting(Fallen::name).containsExactly("Rui Lobo", "Tomé Sá");
        assertThat(day.population()).isEqualTo(12);
        assertThat(reloaded.days(OTHER)).isEmpty();
        assertThat(reloaded.villages()).containsEntry(VILLAGE, 2);
    }

    @Test
    void writing_a_day_marks_it_to_be_saved_and_only_the_last_days_are_kept() {
        var data = new ChronicleSavedData();
        assertThat(data.isDirty()).isFalse();
        for (int day = 0; day < DayLedgers.DAYS_KEPT + 3; day++) {
            data.note(VILLAGE, day, ledger -> ledger.under(Sky.RAIN));
        }

        assertThat(data.isDirty()).isTrue();
        assertThat(roundTrip(data).days(VILLAGE)).hasSize(DayLedgers.DAYS_KEPT).first().extracting(DayLedger::day).isEqualTo(3L);
    }

    @Test
    void a_world_from_before_has_no_days_and_a_bad_day_is_skipped_not_the_rest() {
        assertThat(ChronicleSavedData.CODEC.parse(NbtOps.INSTANCE, new CompoundTag()).getOrThrow().days(VILLAGE)).isEmpty();

        var data = new ChronicleSavedData();
        data.note(VILLAGE, 1, day -> day.under(Sky.RAIN));
        data.note(VILLAGE, 2, day -> day.under(Sky.CLEAR));
        var tag = (CompoundTag) ChronicleSavedData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        var days = tag.getListOrEmpty("villages").getCompoundOrEmpty(0).getListOrEmpty("days");
        days.getCompoundOrEmpty(0).remove("day");
        days.getCompoundOrEmpty(1).putString("sky", "fog");

        var read = ChronicleSavedData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow().days(VILLAGE);

        assertThat(read).extracting(DayLedger::day).containsExactly(2L);
        assertThat(read.getFirst().sky()).isEqualTo(Sky.CLEAR);
    }

    private static ChronicleSavedData roundTrip(ChronicleSavedData data) {
        Tag tag = ChronicleSavedData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        return ChronicleSavedData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
    }
}
