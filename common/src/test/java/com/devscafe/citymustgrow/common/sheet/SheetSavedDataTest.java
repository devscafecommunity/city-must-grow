package com.devscafe.citymustgrow.common.sheet;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.progression.PerkTree;
import com.devscafe.citymustgrow.core.progression.Practice;
import com.devscafe.citymustgrow.core.progression.Sheet;
import com.devscafe.citymustgrow.core.progression.Skill;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import org.junit.jupiter.api.Test;

class SheetSavedDataTest {

    private static final UUID RITA = new UUID(1, 2);
    private static final UUID RUI = new UUID(3, 4);

    @Test
    void every_sheet_and_commander_survives_a_save_and_a_load() {
        var data = new SheetSavedData();
        var sheet = Sheet.NEW.practise(PerkTree.DEFAULT, Practice.MELEE_HIT, 600).sheet().take(PerkTree.DEFAULT, "strong_arm").sheet()
                .practise(PerkTree.DEFAULT, Practice.RIDDEN_BLOCK, 7).sheet();
        data.put(RITA, sheet);
        data.put(RUI, Sheet.NEW.practise(PerkTree.DEFAULT, Practice.TRADED_EMERALD, 3).sheet());
        var village = new VillageId(new UUID(9, 9));
        data.command(village, RUI);

        var tag = SheetSavedData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        var loaded = SheetSavedData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();

        assertThat(loaded.sheet(RITA)).isEqualTo(sheet);
        assertThat(loaded.sheet(RITA).level(Skill.COMBAT)).isEqualTo(2);
        assertThat(loaded.sheet(RUI).xp(Skill.TRADE)).isEqualTo(6);
        assertThat(loaded.commander(village)).contains(RUI);
        assertThat(loaded.sheet(new UUID(7, 7))).isEqualTo(Sheet.NEW);
    }

    @Test
    void a_skill_this_version_does_not_know_is_skipped_and_a_broken_sheet_spares_the_others() {
        var data = new SheetSavedData();
        data.put(RITA, Sheet.NEW.practise(PerkTree.DEFAULT, Practice.MELEE_HIT, 300).sheet());
        var tag = (CompoundTag) SheetSavedData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        var players = tag.getListOrEmpty("players");
        var rita = players.getCompoundOrEmpty(0);
        rita.getCompoundOrEmpty("xp").putLong("alchemy", 999);
        var broken = new CompoundTag();
        broken.put("player", StringTag.valueOf("not a uuid"));
        var list = new ListTag();
        list.add(rita);
        list.add(broken);
        tag.put("players", list);

        var loaded = SheetSavedData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();

        assertThat(loaded.sheet(RITA).xp(Skill.COMBAT)).isEqualTo(300);
    }

    @Test
    void the_commander_changes_with_whoever_uses_the_table_last() {
        var data = new SheetSavedData();
        var village = new VillageId(new UUID(5, 5));
        assertThat(data.commander(village)).isEmpty();
        data.command(village, RITA);
        data.command(village, RUI);
        assertThat(data.commander(village)).contains(RUI);
    }
}
