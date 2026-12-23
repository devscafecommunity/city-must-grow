package com.devscafe.citymustgrow.common.apprentice;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.apprentice.Apprenticeship;
import com.devscafe.citymustgrow.core.apprentice.Ledger;
import com.devscafe.citymustgrow.core.apprentice.Rank;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import org.junit.jupiter.api.Test;

class ApprenticeSavedDataTest {

    private static final UUID RITA = new UUID(1, 2);
    private static final UUID RUI = new UUID(3, 4);

    private static Ledger bound() {
        return new Ledger(Optional.of(new Apprenticeship("smith", new UUID(5, 6).toString(), new UUID(7, 8).toString(), 8,
                Map.of("spears", 1), 12, 40, true, Map.of("order", "garrison"), List.of("heat/burnt", "blows/clean"))),
                Map.of("smith", Rank.JOURNEYMAN, "baker", Rank.MASTER), 55);
    }

    @Test
    void every_players_ledger_survives_a_save_and_a_load() {
        var data = new ApprenticeSavedData();
        data.put(RITA, bound());
        data.put(RUI, new Ledger(Optional.empty(), Map.of("smith", Rank.MASTER), 0));

        var tag = ApprenticeSavedData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        var loaded = ApprenticeSavedData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();

        assertThat(loaded.ledger(RITA)).isEqualTo(bound());
        assertThat(loaded.ledger(RUI).mastered("smith")).isTrue();
        assertThat(loaded.ledger(RUI).bound()).isFalse();
        assertThat(loaded.ledger(new UUID(9, 9))).isEqualTo(Ledger.EMPTY);
    }

    @Test
    void a_world_saved_before_apprenticeships_loads_with_nobody_of_any_craft() {
        var loaded = ApprenticeSavedData.CODEC.parse(NbtOps.INSTANCE, new CompoundTag()).getOrThrow();

        assertThat(loaded.ledger(RITA)).isEqualTo(Ledger.EMPTY);
        assertThat(new ApprenticeSavedData().known(RITA)).isEmpty();
    }

    @Test
    void a_rank_nobody_knows_is_dropped_a_bare_entry_reads_with_its_defaults_and_a_broken_one_spares_the_others() {
        var data = new ApprenticeSavedData();
        data.put(RITA, bound());
        var tag = (CompoundTag) ApprenticeSavedData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        var players = tag.getListOrEmpty("players");
        players.getCompoundOrEmpty(0).getCompoundOrEmpty("ranks").putString("tanner", "grand vizier");
        var broken = new CompoundTag();
        broken.put("player", StringTag.valueOf("not a uuid"));
        players.add(broken);
        var bare = new CompoundTag();
        bare.put("player", net.minecraft.core.UUIDUtil.CODEC.encodeStart(NbtOps.INSTANCE, RUI).getOrThrow());
        var current = new CompoundTag();
        current.putString("craft", "smith");
        bare.put("current", current);
        players.add(bare);

        var loaded = ApprenticeSavedData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();

        assertThat(loaded.ledger(RITA).ranks()).containsOnlyKeys("baker", "smith");
        assertThat(loaded.ledger(RITA).current()).isEqualTo(bound().current());
        var rui = loaded.ledger(RUI).current().orElseThrow();
        assertThat(rui.craft()).isEqualTo("smith");
        assertThat(rui.chapter()).isZero();
        assertThat(rui.progress()).isEmpty();
        assertThat(rui.without()).isFalse();
    }
}
