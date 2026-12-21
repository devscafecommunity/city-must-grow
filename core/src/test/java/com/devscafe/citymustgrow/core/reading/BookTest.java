package com.devscafe.citymustgrow.core.reading;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devscafe.citymustgrow.core.progression.Skill;
import org.junit.jupiter.api.Test;

class BookTest {

    @Test
    void a_book_reads_in_whole_game_days_and_its_words_default_to_lang_lines_of_its_id() {
        var book = Book.of("mircilium_the_great", Skill.LEADERSHIP, 500, 25, 1.5, Rarity.UNCOMMON, 12);
        assertThat(book.readingTicks()).isEqualTo(36_000);
        assertThat(book.title()).isEqualTo("citymustgrow.skillbook.mircilium_the_great.title");
        assertThat(book.author()).isEqualTo("citymustgrow.skillbook.mircilium_the_great.author");
        assertThat(book.quote()).isEqualTo("citymustgrow.skillbook.mircilium_the_great.quote");
    }

    @Test
    void a_book_read_in_less_than_a_day_or_with_impossible_numbers_is_refused() {
        // The user's rule: books take a long while to read (a day of the game at least).
        assertThatThrownBy(() -> Book.of("quick", Skill.TRADE, 100, 10, 0.5, Rarity.COMMON, 4))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Book.of("chance", Skill.TRADE, 100, 101, 1, Rarity.COMMON, 4))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Book.of("negative", Skill.TRADE, -1, 10, 1, Rarity.COMMON, 4))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Book.of("price", Skill.TRADE, 10, 10, 1, Rarity.COMMON, -4))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Book.of("", Skill.TRADE, 10, 10, 1, Rarity.COMMON, 4))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void the_shortest_book_takes_one_whole_day() {
        assertThat(Book.of("day", Skill.RIDING, 0, 0, 1, Rarity.COMMON, 0).readingTicks()).isEqualTo(Book.TICKS_PER_DAY);
        assertThat(Book.TICKS_PER_DAY).isEqualTo(24_000);
    }
}
