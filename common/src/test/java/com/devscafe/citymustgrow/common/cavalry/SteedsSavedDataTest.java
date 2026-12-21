package com.devscafe.citymustgrow.common.cavalry;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

class SteedsSavedDataTest {

    private static final UUID HORSE = new UUID(9, 1);
    private static final UUID OTHER = new UUID(9, 2);

    @Test
    void a_horse_sent_back_unseen_is_remembered_across_a_save() {
        var data = new SteedsSavedData();
        data.release(HORSE);

        var reloaded = roundTrip(data);

        assertThat(reloaded.released(HORSE)).isTrue();
        assertThat(reloaded.released(OTHER)).isFalse();
    }

    @Test
    void taken_back_once_and_then_forgotten() {
        var data = new SteedsSavedData();
        data.release(HORSE);

        assertThat(data.takeBack(HORSE)).isTrue();
        assertThat(data.takeBack(HORSE)).isFalse();
        assertThat(roundTrip(data).released(HORSE)).isFalse();
    }

    @Test
    void releasing_marks_it_to_be_saved_only_when_something_changed() {
        var data = new SteedsSavedData();
        assertThat(data.takeBack(HORSE)).isFalse();
        assertThat(data.isDirty()).isFalse();
        data.release(HORSE);
        assertThat(data.isDirty()).isTrue();
    }

    @Test
    void a_world_from_before_has_none() {
        var empty = SteedsSavedData.CODEC.parse(NbtOps.INSTANCE, new CompoundTag()).getOrThrow();
        assertThat(empty.released(HORSE)).isFalse();
    }

    private static SteedsSavedData roundTrip(SteedsSavedData data) {
        Tag tag = SteedsSavedData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        return SteedsSavedData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
    }
}
