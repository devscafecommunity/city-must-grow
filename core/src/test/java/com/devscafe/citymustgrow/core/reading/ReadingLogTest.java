package com.devscafe.citymustgrow.core.reading;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.progression.PerkTree;
import com.devscafe.citymustgrow.core.progression.Sheet;
import com.devscafe.citymustgrow.core.progression.Skill;
import com.devscafe.citymustgrow.core.progression.XpCurve;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class ReadingLogTest {

    private static final UUID ME = new UUID(1, 2);
    private static final UUID THIEF = new UUID(9, 9);
    private static final PerkTree TREE = PerkTree.DEFAULT;
    private static final Book TRADE = Book.of("wealth_of_kingdoms", Skill.TRADE, 300, 100, 1, Rarity.COMMON, 8);
    private static final Book NEVER = Book.of("dull_ledger", Skill.TRADE, 300, 0, 1, Rarity.COMMON, 8);

    /** A sheet with trade at level 2 and Haggler taken: Eye for Business is locked by the pair. */
    private static Sheet haggler() {
        var sheet = new Sheet(Map.of(Skill.TRADE, XpCurve.threshold(2) * 100), List.of(), Map.of());
        return sheet.take(TREE, "haggler").sheet();
    }

    @Test
    void a_new_book_is_started_and_a_bookmark_of_the_reader_put_in_it() {
        var log = ReadingLog.NEW;
        assertThat(log.decide(Optional.of(TRADE), ME, Optional.empty(), true)).isEqualTo(ReadingLog.Use.START);
        var opened = log.open(TRADE, ME, Optional.empty());
        assertThat(opened.mark()).isEqualTo(new Bookmark(ME, 1, 0, TRADE.readingTicks()));
        assertThat(opened.log().current()).contains(new ReadingLog.Current(TRADE.id(), 1, 0, TRADE.readingTicks()));
        assertThat(opened.log().copies()).isEqualTo(1);
    }

    @Test
    void each_use_is_judged_by_the_first_rule_that_holds() {
        var started = ReadingLog.NEW.open(TRADE, ME, Optional.empty());
        var log = started.log();
        var mark = started.mark();
        assertThat(log.decide(Optional.empty(), ME, Optional.of(mark), true)).isEqualTo(ReadingLog.Use.BLANK);
        assertThat(log.decide(Optional.of(TRADE), ME, Optional.of(mark), false)).isEqualTo(ReadingLog.Use.OFF);
        assertThat(log.decide(Optional.of(TRADE), ME, Optional.of(mark), true)).isEqualTo(ReadingLog.Use.PROGRESS);
        assertThat(log.decide(Optional.of(TRADE), ME, Optional.of(mark.advance(TRADE.readingTicks())), true))
                .isEqualTo(ReadingLog.Use.FINISH);
        // Someone else's bookmark is not theirs to finish: they start the book over.
        assertThat(ReadingLog.NEW.decide(Optional.of(TRADE), THIEF, Optional.of(mark.advance(TRADE.readingTicks())), true))
                .isEqualTo(ReadingLog.Use.START);
        var read = log.finish(TRADE, haggler(), TREE, SimRandom.seeded(1)).log();
        assertThat(read.decide(Optional.of(TRADE), ME, Optional.empty(), true)).isEqualTo(ReadingLog.Use.KNOWN);
    }

    @Test
    void a_book_put_down_for_another_is_resumed_where_its_bookmark_was() {
        var other = Book.of("five_stones", Skill.COMBAT, 300, 10, 1, Rarity.COMMON, 8);
        var first = ReadingLog.NEW.open(TRADE, ME, Optional.empty());
        var markA = first.mark().advance(5_000);
        var second = first.log().seen(markA).open(other, ME, Optional.empty());
        assertThat(second.log().current().orElseThrow().book()).isEqualTo(other.id());
        assertThat(second.log().decide(Optional.of(TRADE), ME, Optional.of(markA), true)).isEqualTo(ReadingLog.Use.RESUME);
        var back = second.log().open(TRADE, ME, Optional.of(markA));
        assertThat(back.mark()).isEqualTo(markA);
        assertThat(back.log().current()).contains(new ReadingLog.Current(TRADE.id(), 1, 5_000, TRADE.readingTicks()));
        assertThat(back.log().copies()).isEqualTo(2);
    }

    @Test
    void a_stolen_book_is_started_over_by_the_thief_and_the_reader_keeps_waiting_for_it() {
        var mine = ReadingLog.NEW.open(TRADE, ME, Optional.empty());
        var stolen = mine.mark().advance(20_000);
        var theirs = ReadingLog.NEW.open(TRADE, THIEF, Optional.of(stolen));
        assertThat(theirs.mark()).isEqualTo(new Bookmark(THIEF, 1, 0, TRADE.readingTicks()));
        assertThat(mine.log().seen(stolen).current().orElseThrow().read()).isEqualTo(20_000);
    }

    @Test
    void seeing_another_copy_changes_nothing() {
        var log = ReadingLog.NEW.open(TRADE, ME, Optional.empty()).log();
        assertThat(log.seen(new Bookmark(ME, 7, 900, 1000))).isEqualTo(log);
        assertThat(ReadingLog.NEW.seen(new Bookmark(ME, 1, 900, 1000))).isEqualTo(ReadingLog.NEW);
    }

    @Test
    void finishing_teaches_the_books_skill_and_logs_it_read() {
        var log = ReadingLog.NEW.open(NEVER, ME, Optional.empty()).log();
        var study = log.finish(NEVER, Sheet.NEW, TREE, SimRandom.seeded(3));
        assertThat(study.sheet().xp(Skill.TRADE)).isEqualTo(300);
        assertThat(study.raised()).containsExactly(Skill.TRADE);
        assertThat(study.log().finished()).containsExactly(NEVER.id());
        assertThat(study.log().current()).isEmpty();
        assertThat(study.perk()).isEmpty();
        assertThat(study.log().perks()).isEmpty();
    }

    @Test
    void a_sure_book_unlocks_the_perk_the_pair_had_locked() {
        var log = ReadingLog.NEW.open(TRADE, ME, Optional.empty()).log();
        var study = log.finish(TRADE, haggler(), TREE, SimRandom.seeded(3));
        assertThat(study.perk()).contains("eye_for_business");
        assertThat(study.log().perks()).containsExactly("eye_for_business");
        // The sheet itself is untouched: the perk is the book's, held beside it.
        assertThat(study.sheet().perks()).containsExactly("haggler");
        assertThat(Learned.withPerks(study.sheet(), study.log().perks()).modifier(TREE, com.devscafe.citymustgrow.core.progression.Effect.XP_GAIN))
                .isEqualTo(25);
    }

    @Test
    void a_book_with_no_chance_never_unlocks_and_with_no_locked_pair_there_is_nothing_to_unlock() {
        var log = ReadingLog.NEW.open(NEVER, ME, Optional.empty()).log();
        assertThat(log.finish(NEVER, haggler(), TREE, SimRandom.seeded(3)).perk()).isEmpty();
        assertThat(ReadingLog.NEW.finish(TRADE, Sheet.NEW, TREE, SimRandom.seeded(3)).perk()).isEmpty();
    }

    @Test
    void a_perk_already_unlocked_by_a_book_is_not_unlocked_again() {
        var once = ReadingLog.NEW.finish(TRADE, haggler(), TREE, SimRandom.seeded(3));
        var second = Book.of("poor_ricardo", Skill.TRADE, 300, 100, 1, Rarity.COMMON, 8);
        var twice = once.log().finish(second, once.sheet(), TREE, SimRandom.seeded(4));
        assertThat(twice.perk()).isEmpty();
        assertThat(twice.log().perks()).containsExactly("eye_for_business");
    }

    @Test
    void the_unlock_chance_is_the_books_over_many_readers() {
        var even = Book.of("even", Skill.TRADE, 0, 30, 1, Rarity.COMMON, 0);
        long unlocked = IntStream.range(0, 2_000).filter(seed -> ReadingLog.NEW
                .finish(even, haggler(), TREE, ReadingLog.roll(42L, new UUID(seed, seed), even.id(), 0)).perk().isPresent()).count();
        assertThat(unlocked).isBetween(500L, 700L);
    }

    @Test
    void the_roll_is_the_same_for_the_same_world_player_book_and_count_and_differs_otherwise() {
        var a = ReadingLog.roll(42L, ME, "x", 0).nextLong();
        assertThat(ReadingLog.roll(42L, ME, "x", 0).nextLong()).isEqualTo(a);
        assertThat(ReadingLog.roll(43L, ME, "x", 0).nextLong()).isNotEqualTo(a);
        assertThat(ReadingLog.roll(42L, THIEF, "x", 0).nextLong()).isNotEqualTo(a);
        assertThat(ReadingLog.roll(42L, ME, "y", 0).nextLong()).isNotEqualTo(a);
        assertThat(ReadingLog.roll(42L, ME, "x", 1).nextLong()).isNotEqualTo(a);
    }

    @Test
    void finishing_a_book_that_is_not_the_current_keeps_the_current() {
        var other = Book.of("five_stones", Skill.COMBAT, 300, 10, 1, Rarity.COMMON, 8);
        var log = ReadingLog.NEW.open(other, ME, Optional.empty()).log();
        var study = log.finish(NEVER, Sheet.NEW, TREE, SimRandom.seeded(3));
        assertThat(study.log().current().orElseThrow().book()).isEqualTo(other.id());
    }

    @Test
    void the_skill_learned_tops_at_the_last_level() {
        var top = new Sheet(Map.of(Skill.TRADE, XpCurve.threshold(XpCurve.MAX_LEVEL) * 100), List.of(), Map.of());
        var study = ReadingLog.NEW.finish(NEVER, top, TREE, SimRandom.seeded(3));
        assertThat(study.sheet().level(Skill.TRADE)).isEqualTo(XpCurve.MAX_LEVEL);
        assertThat(study.raised()).isEmpty();
    }
}
