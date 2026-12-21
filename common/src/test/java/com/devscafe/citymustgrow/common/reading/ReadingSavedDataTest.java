package com.devscafe.citymustgrow.common.reading;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.progression.PerkTree;
import com.devscafe.citymustgrow.core.progression.Sheet;
import com.devscafe.citymustgrow.core.progression.Skill;
import com.devscafe.citymustgrow.core.reading.Book;
import com.devscafe.citymustgrow.core.reading.Bookmark;
import com.devscafe.citymustgrow.core.reading.Rarity;
import com.devscafe.citymustgrow.core.reading.ReadingLog;
import com.devscafe.citymustgrow.protocol.ReadingView;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import org.junit.jupiter.api.Test;

class ReadingSavedDataTest {

    private static final UUID RITA = new UUID(1, 2);
    private static final UUID RUI = new UUID(3, 4);
    private static final Book LEDGER = Book.of("ledger", Skill.TRADE, 300, 0, 1, Rarity.COMMON, 8);
    private static final Book STONES = Book.of("stones", Skill.COMBAT, 300, 0, 2, Rarity.RARE, 30);

    @Test
    void every_reading_survives_a_save_and_a_load() {
        var data = new ReadingSavedData();
        var read = ReadingLog.NEW.open(LEDGER, RITA, Optional.empty()).log().finish(LEDGER, Sheet.NEW, PerkTree.DEFAULT,
                SimRandom.seeded(1)).log();
        var opened = read.open(STONES, RITA, Optional.empty());
        var rita = opened.log().seen(opened.mark().advance(7_000));
        data.put(RITA, rita);
        data.put(RUI, new ReadingLog(Optional.empty(), java.util.List.of(), java.util.List.of("eye_for_business"), 3));

        var tag = ReadingSavedData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        var loaded = ReadingSavedData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();

        assertThat(loaded.log(RITA)).isEqualTo(rita);
        assertThat(loaded.log(RITA).current().orElseThrow().read()).isEqualTo(7_000);
        assertThat(loaded.log(RUI).perks()).containsExactly("eye_for_business");
        assertThat(loaded.log(new UUID(7, 7))).isEqualTo(ReadingLog.NEW);
    }

    @Test
    void a_reading_that_cannot_be_read_is_dropped_and_the_others_kept() {
        var data = new ReadingSavedData();
        data.put(RITA, ReadingLog.NEW.open(LEDGER, RITA, Optional.empty()).log());
        var tag = (CompoundTag) ReadingSavedData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        var broken = new CompoundTag();
        broken.put("player", StringTag.valueOf("not a uuid"));
        ((ListTag) tag.get("players")).add(broken);
        var loaded = ReadingSavedData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
        assertThat(loaded.log(RITA).current()).isPresent();
    }

    @Test
    void the_view_shows_a_book_not_carried_as_away_and_skips_books_gone_from_the_data_packs() {
        var log = ReadingLog.NEW.open(LEDGER, RITA, Optional.empty()).log().seen(new Bookmark(RITA, 1, 6_000, LEDGER.readingTicks()));
        var finished = new ReadingLog(log.current(), java.util.List.of("stones", "gone"), java.util.List.of("hunter"), 1);
        var view = ReadingViews.of(true, finished, Map.of(LEDGER.id(), LEDGER, STONES.id(), STONES), Optional.empty());
        var current = view.current().orElseThrow();
        assertThat(current.where()).isEqualTo(ReadingView.Where.AWAY);
        assertThat(current.read()).isEqualTo(6_000);
        assertThat(current.title()).isEqualTo(LEDGER.title());
        assertThat(view.read()).singleElement().extracting(ReadingView.Read::quote).isEqualTo(STONES.quote());
        assertThat(view.perks()).containsExactly("hunter");
        assertThat(ReadingViews.of(false, ReadingLog.NEW, Map.of(), Optional.empty())).isEqualTo(
                new ReadingView(false, Optional.empty(), java.util.List.of(), java.util.List.of()));
    }

    @Test
    void days_read_to_a_tenth() {
        assertThat(Readings.days(36_000)).isEqualTo("1.5");
        assertThat(Readings.days(-5)).isEqualTo("0.0");
    }
}
