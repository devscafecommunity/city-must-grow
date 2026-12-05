package com.devscafe.citymustgrow.common.request;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.request.RequestRules;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

class RequestSavedDataTest {

    private static final UUID VILLAGER = new UUID(1, 2);
    private static final UUID PLAYER = new UUID(3, 4);

    private static RequestSavedData roundTrip(RequestSavedData data) {
        Tag tag = RequestSavedData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        return RequestSavedData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
    }

    @Test
    void queues_and_weekly_counts_survive_an_nbt_round_trip() {
        var data = new RequestSavedData();
        var limits = RequestRules.Limits.defaults();
        data.book().place(VILLAGER, PLAYER, ResourceId.parse("iron_pickaxe"), 2, 11, 987654321L,
                Optional.of(ResourceId.parse("mending")), 1, 1000, 300, limits);
        data.book().place(VILLAGER, new UUID(5, 6), ResourceId.parse("bow"), 0, 6, -5L, Optional.empty(), 0, 1010, 300, limits);

        var reloaded = roundTrip(data);

        assertThat(reloaded.book().all()).isEqualTo(data.book().all());
        assertThat(reloaded.book().nextId()).isEqualTo(data.book().nextId());
        assertThat(reloaded.book().villagerWeek(VILLAGER, 1010)).isEqualTo(2);
        assertThat(reloaded.book().playerWeek(PLAYER, 1010)).isEqualTo(1);
        assertThat(reloaded.book().queue(VILLAGER)).hasSize(2);
    }

    @Test
    void an_empty_file_with_only_the_format_loads() {
        var tag = new CompoundTag();
        tag.putInt("format", 1);

        var loaded = RequestSavedData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();

        assertThat(loaded.book().all()).isEmpty();
        assertThat(loaded.book().nextId()).isEqualTo(1);
    }

    @Test
    void a_damaged_entry_is_skipped_not_fatal() {
        var data = new RequestSavedData();
        data.book().place(VILLAGER, PLAYER, ResourceId.parse("iron_pickaxe"), 0, 5, 1, Optional.empty(), 0, 0, 0,
                RequestRules.Limits.defaults());
        var tag = (CompoundTag) RequestSavedData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        var list = tag.getListOrEmpty("requests");
        list.add(new CompoundTag());
        tag.put("requests", list);

        var loaded = RequestSavedData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();

        assertThat(loaded.book().all()).hasSize(1);
    }
}
