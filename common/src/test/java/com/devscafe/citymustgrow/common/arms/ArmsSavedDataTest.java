package com.devscafe.citymustgrow.common.arms;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.arms.Arms;
import com.devscafe.citymustgrow.core.arms.Drilling;
import com.devscafe.citymustgrow.core.arms.Proficiency;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import org.junit.jupiter.api.Test;

class ArmsSavedDataTest {

    private static final UUID RITA = new UUID(1, 2);
    private static final UUID RUI = new UUID(3, 4);

    @Test
    void every_players_proficiencies_survive_a_save_and_a_load() {
        var data = new ArmsSavedData();
        var rita = Arms.NEW.practise(Proficiency.POLEARM, Drilling.HIT, 600).arms().practise(Proficiency.SHIELD, Drilling.BLOCKED, 7).arms();
        data.put(RITA, rita);
        data.put(RUI, Arms.NEW.practise(Proficiency.BOW, Drilling.KILL, 2).arms());

        var tag = ArmsSavedData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        var loaded = ArmsSavedData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();

        assertThat(loaded.arms(RITA)).isEqualTo(rita);
        assertThat(loaded.arms(RITA).level(Proficiency.POLEARM)).isEqualTo(2);
        assertThat(loaded.arms(RUI).xp(Proficiency.BOW)).isEqualTo(20);
        assertThat(loaded.arms(new UUID(7, 7))).isEqualTo(Arms.NEW);
    }

    @Test
    void a_proficiency_this_version_does_not_know_is_skipped_and_a_broken_entry_spares_the_others() {
        var data = new ArmsSavedData();
        data.put(RITA, Arms.NEW.practise(Proficiency.ONE_HANDED, Drilling.HIT, 30).arms());
        var tag = (CompoundTag) ArmsSavedData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        var players = tag.getListOrEmpty("players");
        players.getCompoundOrEmpty(0).getCompoundOrEmpty("xp").putLong("sling", 999);
        var broken = new CompoundTag();
        broken.put("player", StringTag.valueOf("not a uuid"));
        players.add(broken);

        var loaded = ArmsSavedData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();

        assertThat(loaded.arms(RITA).xp(Proficiency.ONE_HANDED)).isEqualTo(30);
        assertThat(loaded.arms(RITA).centiXp()).containsOnlyKeys(Proficiency.ONE_HANDED);
    }
}
