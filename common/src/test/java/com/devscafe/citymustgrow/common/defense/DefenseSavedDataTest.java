package com.devscafe.citymustgrow.common.defense;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.OptionalLong;
import java.util.UUID;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

class DefenseSavedDataTest {

    private static final VillageId VILLAGE = new VillageId(new UUID(0, 1));
    private static final VillageId OTHER = new VillageId(new UUID(0, 2));
    private static final UUID GOLEM = new UUID(7, 1);
    private static final UUID SECOND_GOLEM = new UUID(7, 2);

    @Test
    void hired_guards_and_the_last_hire_survive_an_nbt_round_trip() {
        var data = new DefenseSavedData();
        data.hire(VILLAGE, GOLEM, 100);
        data.hire(VILLAGE, SECOND_GOLEM, 24_100);
        data.hire(OTHER, new UUID(7, 3), 5);

        var reloaded = roundTrip(data);

        assertThat(reloaded.hired(VILLAGE)).containsExactly(GOLEM, SECOND_GOLEM);
        assertThat(reloaded.lastHire(VILLAGE)).hasValue(24_100);
        assertThat(reloaded.hired(OTHER)).containsExactly(new UUID(7, 3));
    }

    @Test
    void villages_that_never_hired_have_no_guards_and_no_last_hire() {
        var data = new DefenseSavedData();

        assertThat(data.hired(VILLAGE)).isEmpty();
        assertThat(data.lastHire(VILLAGE)).isEqualTo(OptionalLong.empty());
    }

    @Test
    void a_dismissed_guard_is_forgotten_but_the_last_hire_is_kept() {
        var data = new DefenseSavedData();
        data.hire(VILLAGE, GOLEM, 100);

        data.dismiss(VILLAGE, GOLEM);

        assertThat(roundTrip(data).hired(VILLAGE)).isEmpty();
        assertThat(roundTrip(data).lastHire(VILLAGE)).hasValue(100);
    }

    @Test
    void changes_mark_the_data_dirty() {
        var data = new DefenseSavedData();
        data.hire(VILLAGE, GOLEM, 100);

        assertThat(data.isDirty()).isTrue();
    }

    private static DefenseSavedData roundTrip(DefenseSavedData data) {
        Tag tag = DefenseSavedData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        return DefenseSavedData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
    }
}
